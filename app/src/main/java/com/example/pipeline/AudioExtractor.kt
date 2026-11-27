package com.example.pipeline

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

object AudioExtractor {
    private const val MAX_CHUNK_BYTES = 15 * 1024 * 1024 // Stay well below Gemini's 20MB inline limit
    const val AI_CHUNK_DURATION_US = 4 * 60 * 1_000_000L // 4-minute chunks for reliable long-video AI

    data class AudioChunk(
        val file: File,
        val mimeType: String,
        val startMs: Long,
        val endMs: Long
    )

    /**
     * Splits long video audio into <= 4-minute M4A chunks so videos of any length (e.g. 30m, 1h, 2h)
     * can be transcribed and translated without exceeding Gemini's 20MB payload limit or 60s timeout.
     */
    suspend fun extractAudioChunksForAi(
        context: Context,
        sourceUri: Uri,
        workDir: File,
        totalDurationMs: Long,
        onProgress: (Float) -> Unit
    ): List<AudioChunk> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, sourceUri, null)
            val audioTrackIndex = findAudioTrack(extractor)
                ?: throw IllegalStateException("វីដេអូនេះមិនមានសំឡេងដើមសម្រាប់បកប្រែទេ។")

            extractor.selectTrack(audioTrackIndex)
            val inputFormat = extractor.getTrackFormat(audioTrackIndex)
            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                (totalDurationMs * 1000L).coerceAtLeast(1L)
            }

            if (inputMime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                val fastChunks = remuxAacIntoChunks(extractor, inputFormat, workDir, durationUs, onProgress)
                if (fastChunks.isNotEmpty() && fastChunks.all { it.file.length() in 1..MAX_CHUNK_BYTES }) {
                    return@withContext fastChunks
                }
                fastChunks.forEach { it.file.delete() }
            }

            // Re-encode path for MOV PCM/ALAC/AC3 or high-bitrate AAC -> compact 48kbps mono AAC chunks
            extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val encodedChunks = transcodeIntoCompactAacChunks(extractor, inputFormat, workDir, durationUs, onProgress)
            if (encodedChunks.isEmpty()) {
                throw IllegalStateException("មិនអាចបំបែកសំឡេងចេញពីវីដេអូបានទេ។")
            }
            encodedChunks
        } finally {
            runCatching { extractor.release() }
        }
    }

    private suspend fun remuxAacIntoChunks(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        workDir: File,
        totalDurationUs: Long,
        onProgress: (Float) -> Unit
    ): List<AudioChunk> {
        val chunks = mutableListOf<AudioChunk>()
        val maxBuf = if (inputFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            inputFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(64 * 1024)
        } else 256 * 1024
        val buffer = ByteBuffer.allocate(maxBuf)
        val info = MediaCodec.BufferInfo()

        var chunkIndex = 0
        var chunkStartUs = 0L
        var lastPtsUs = 0L
        var currentFile = File(workDir, "chunk_$chunkIndex.m4a")
        var muxer = MediaMuxer(currentFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var outTrack = muxer.addTrack(inputFormat)
        muxer.start()
        var muxerOpen = true

        try {
            while (true) {
                coroutineContext.ensureActive()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val samplePtsUs = extractor.sampleTime.coerceAtLeast(0L)
                if (samplePtsUs - chunkStartUs >= AI_CHUNK_DURATION_US && lastPtsUs > chunkStartUs) {
                    muxer.stop()
                    muxer.release()
                    muxerOpen = false
                    chunks.add(
                        AudioChunk(
                            file = currentFile,
                            mimeType = "audio/mp4",
                            startMs = chunkStartUs / 1000L,
                            endMs = lastPtsUs / 1000L
                        )
                    )

                    chunkIndex++
                    chunkStartUs = samplePtsUs
                    currentFile = File(workDir, "chunk_$chunkIndex.m4a")
                    muxer = MediaMuxer(currentFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    outTrack = muxer.addTrack(inputFormat)
                    muxer.start()
                    muxerOpen = true
                }

                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = (samplePtsUs - chunkStartUs).coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(outTrack, buffer, info)
                lastPtsUs = samplePtsUs
                onProgress((samplePtsUs.toFloat() / totalDurationUs).coerceIn(0f, 1f))
                extractor.advance()
            }

            if (muxerOpen) {
                runCatching { muxer.stop() }
                runCatching { muxer.release() }
                muxerOpen = false
                if (currentFile.exists() && currentFile.length() > 0L) {
                    chunks.add(
                        AudioChunk(
                            file = currentFile,
                            mimeType = "audio/mp4",
                            startMs = chunkStartUs / 1000L,
                            endMs = maxOf(lastPtsUs / 1000L, (chunkStartUs / 1000L) + 1000L)
                        )
                    )
                }
            }
        } finally {
            if (muxerOpen) {
                runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }
        }
        return chunks
    }

    private suspend fun transcodeIntoCompactAacChunks(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        workDir: File,
        totalDurationUs: Long,
        onProgress: (Float) -> Unit
    ): List<AudioChunk> {
        val mime = inputFormat.getString(MediaFormat.KEY_MIME)
            ?: throw IllegalStateException("Unsupported audio format")
        val targetRate = 24000
        val chunks = mutableListOf<AudioChunk>()

        val decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(inputFormat, null, null, 0)
        decoder.start()

        var sourceSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var sourceChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

        var chunkIndex = 0
        var chunkStartMs = 0L
        var samplesInChunk = 0L
        val maxSamplesPerChunk = (AI_CHUNK_DURATION_US / 1_000_000L) * targetRate

        var encPair = createChunkEncoder(workDir, chunkIndex, targetRate)
        val decInfo = MediaCodec.BufferInfo()
        val encInfo = MediaCodec.BufferInfo()
        var decInputDone = false
        var decOutputDone = false

        try {
            while (!decOutputDone) {
                coroutineContext.ensureActive()
                if (!decInputDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decInputDone = true
                        } else {
                            val pts = extractor.sampleTime.coerceAtLeast(0L)
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            onProgress((pts.toFloat() / totalDurationUs).coerceIn(0f, 1f))
                            extractor.advance()
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(decInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val fmt = decoder.outputFormat
                        if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sourceSampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) sourceChannels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                    outIdx >= 0 -> {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && decInfo.size > 0) {
                            val mono = extractMonoResampledBlock(outBuf, decInfo.offset, decInfo.size, sourceChannels, sourceSampleRate, targetRate)
                            feedPcmToChunkEncoder(encPair, mono, targetRate, samplesInChunk, encInfo)
                            samplesInChunk += mono.size

                            if (samplesInChunk >= maxSamplesPerChunk) {
                                finishChunkEncoder(encPair, targetRate, samplesInChunk, encInfo)
                                val chunkDurationMs = (samplesInChunk * 1000L) / targetRate
                                chunks.add(
                                    AudioChunk(
                                        file = encPair.file,
                                        mimeType = "audio/mp4",
                                        startMs = chunkStartMs,
                                        endMs = chunkStartMs + chunkDurationMs
                                    )
                                )
                                chunkStartMs += chunkDurationMs
                                chunkIndex++
                                samplesInChunk = 0L
                                encPair = createChunkEncoder(workDir, chunkIndex, targetRate)
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decOutputDone = true
                        }
                    }
                }
            }

            finishChunkEncoder(encPair, targetRate, samplesInChunk, encInfo)
            if (samplesInChunk > 0L && encPair.file.exists() && encPair.file.length() > 0L) {
                val chunkDurationMs = (samplesInChunk * 1000L) / targetRate
                chunks.add(
                    AudioChunk(
                        file = encPair.file,
                        mimeType = "audio/mp4",
                        startMs = chunkStartMs,
                        endMs = chunkStartMs + chunkDurationMs
                    )
                )
            }
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { encPair.closeSafe() }
        }
        return chunks
    }

    private class ChunkEncoderHolder(
        val file: File,
        val encoder: MediaCodec,
        val muxer: MediaMuxer,
        var trackIndex: Int = -1,
        var muxerStarted: Boolean = false,
        var closed: Boolean = false
    ) {
        fun closeSafe() {
            if (closed) return
            closed = true
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun createChunkEncoder(workDir: File, chunkIndex: Int, sampleRate: Int): ChunkEncoderHolder {
        val file = File(workDir, "chunk_$chunkIndex.m4a")
        val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 48_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        return ChunkEncoderHolder(file, encoder, muxer)
    }

    private fun feedPcmToChunkEncoder(
        holder: ChunkEncoderHolder,
        pcm: ShortArray,
        sampleRate: Int,
        baseSamplesWritten: Long,
        encInfo: MediaCodec.BufferInfo
    ) {
        var offset = 0
        while (offset < pcm.size) {
            val inIdx = holder.encoder.dequeueInputBuffer(10_000)
            if (inIdx >= 0) {
                val inBuf = holder.encoder.getInputBuffer(inIdx)!!
                inBuf.clear()
                val count = (inBuf.remaining() / 2).coerceAtMost(pcm.size - offset)
                val bytes = ByteArray(count * 2)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm, offset, count)
                inBuf.put(bytes)
                val ptsUs = ((baseSamplesWritten + offset) * 1_000_000L) / sampleRate
                holder.encoder.queueInputBuffer(inIdx, 0, bytes.size, ptsUs, 0)
                offset += count
            }
            drainChunkEncoder(holder, encInfo, waitForEos = false)
        }
    }

    private fun finishChunkEncoder(
        holder: ChunkEncoderHolder,
        sampleRate: Int,
        totalSamples: Long,
        encInfo: MediaCodec.BufferInfo
    ) {
        val inIdx = holder.encoder.dequeueInputBuffer(10_000)
        if (inIdx >= 0) {
            val ptsUs = (totalSamples * 1_000_000L) / sampleRate
            holder.encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drainChunkEncoder(holder, encInfo, waitForEos = true)
        }
        holder.closeSafe()
    }

    private fun drainChunkEncoder(
        holder: ChunkEncoderHolder,
        encInfo: MediaCodec.BufferInfo,
        waitForEos: Boolean
    ) {
        while (true) {
            val outIdx = holder.encoder.dequeueOutputBuffer(encInfo, if (waitForEos) 10_000 else 0)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!holder.muxerStarted) {
                        holder.trackIndex = holder.muxer.addTrack(holder.encoder.outputFormat)
                        holder.muxer.start()
                        holder.muxerStarted = true
                    }
                }
                outIdx >= 0 -> {
                    val outBuf = holder.encoder.getOutputBuffer(outIdx)
                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        encInfo.size > 0 && holder.muxerStarted && outBuf != null
                    ) {
                        outBuf.position(encInfo.offset)
                        outBuf.limit(encInfo.offset + encInfo.size)
                        holder.muxer.writeSampleData(holder.trackIndex, outBuf, encInfo)
                    }
                    holder.encoder.releaseOutputBuffer(outIdx, false)
                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
                else -> if (!waitForEos) break
            }
        }
    }

    /**
     * Streams original video audio directly to a 16-bit mono WAV file on disk in O(1) memory,
     * applying stereo center-channel vocal suppression so long videos (1-3 hours) never OOM.
     */
    suspend fun extractBackgroundMusicWav(
        context: Context,
        sourceUri: Uri,
        outputWavFile: File,
        targetSampleRate: Int = 24000,
        bgmGain: Float = 0.28f
    ): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, sourceUri, null)
            val trackIndex = findAudioTrack(extractor) ?: return@withContext false
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext false

            val decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()

            var sourceSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var sourceChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var prevSample = 0f
            var totalDataBytes = 0L

            BufferedOutputStream(FileOutputStream(outputWavFile), 64 * 1024).use { bos ->
                // Write placeholder 44-byte WAV header
                bos.write(buildWavHeader(0L, targetSampleRate, channels = 1))

                try {
                    while (!outputDone) {
                        coroutineContext.ensureActive()
                        if (!inputDone) {
                            val inIdx = decoder.dequeueInputBuffer(10_000)
                            if (inIdx >= 0) {
                                val inBuf = decoder.getInputBuffer(inIdx)!!
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }

                        val outIdx = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val outFmt = decoder.outputFormat
                                if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    sourceSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                }
                                if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    sourceChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                                }
                            }
                            outIdx >= 0 -> {
                                val outBuf = decoder.getOutputBuffer(outIdx)
                                if (outBuf != null && bufferInfo.size > 0) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    val shortCount = bufferInfo.size / 2
                                    val shorts = ShortArray(shortCount)
                                    outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)

                                    val frameCount = shortCount / sourceChannels
                                    val mono = ShortArray(frameCount)
                                    for (f in 0 until frameCount) {
                                        val idx = f * sourceChannels
                                        val sample = if (sourceChannels >= 2) {
                                            val left = shorts[idx].toFloat()
                                            val right = shorts[idx + 1].toFloat()
                                            val side = (left - right) * 0.85f
                                            val mid = (left + right) * 0.5f
                                            prevSample = prevSample * 0.92f + mid * 0.08f
                                            (side + prevSample * 0.45f) * bgmGain
                                        } else {
                                            val raw = shorts[idx].toFloat()
                                            prevSample = prevSample * 0.85f + raw * 0.15f
                                            prevSample * 0.5f * bgmGain
                                        }
                                        mono[f] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                                    }

                                    val resampled = resampleLinear(mono, sourceSampleRate, targetSampleRate)
                                    val outBytes = ByteArray(resampled.size * 2)
                                    ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(resampled)
                                    bos.write(outBytes)
                                    totalDataBytes += outBytes.size
                                }
                                decoder.releaseOutputBuffer(outIdx, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    outputDone = true
                                }
                            }
                        }
                    }
                } finally {
                    runCatching { decoder.stop() }
                    runCatching { decoder.release() }
                }
            }

            if (totalDataBytes <= 0L) return@withContext false

            // Patch exact RIFF header sizes in-place
            RandomAccessFile(outputWavFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(buildWavHeader(totalDataBytes, targetSampleRate, channels = 1))
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun extractMonoResampledBlock(
        outBuf: ByteBuffer,
        offset: Int,
        size: Int,
        sourceChannels: Int,
        sourceSampleRate: Int,
        targetRate: Int
    ): ShortArray {
        outBuf.position(offset)
        outBuf.limit(offset + size)
        val shortCount = size / 2
        val shorts = ShortArray(shortCount)
        outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        val frameCount = shortCount / sourceChannels
        val mono = ShortArray(frameCount)
        for (f in 0 until frameCount) {
            var sum = 0
            for (c in 0 until sourceChannels) {
                sum += shorts[f * sourceChannels + c]
            }
            mono[f] = (sum / sourceChannels).toShort()
        }
        return resampleLinear(mono, sourceSampleRate, targetRate)
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("audio/") == true) return i
        }
        return null
    }

    fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (srcRate == dstRate || input.isEmpty()) return input
        val outLen = ((input.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, input.lastIndex)
            val nextIdx = (idx + 1).coerceIn(0, input.lastIndex)
            val frac = pos - idx
            val sample = input[idx] * (1.0 - frac) + input[nextIdx] * frac
            out[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    fun buildWavHeader(dataByteLength: Long, sampleRate: Int, channels: Int): ByteArray {
        val totalDataLen = (dataByteLength + 36L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val dataLenInt = dataByteLength.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val byteRate = sampleRate * channels * 2
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort())
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * 2).toShort())
            putShort(16.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataLenInt)
        }.array()
    }

    fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int, channels: Int) {
        val byteData = ByteArray(samples.size * 2)
        ByteBuffer.wrap(byteData).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples)
        val header = buildWavHeader(byteData.size.toLong(), sampleRate, channels)
        FileOutputStream(file).use { fos ->
            fos.write(header)
            fos.write(byteData)
        }
    }
}

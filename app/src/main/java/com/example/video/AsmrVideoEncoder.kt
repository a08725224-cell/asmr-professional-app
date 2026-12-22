package com.example.video

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.AmbientProfile
import com.example.model.AspectRatio
import com.example.model.ExportedVideoRecord
import com.example.model.KenBurnsMotion
import com.example.model.ScenePrompt
import com.example.model.VideoFps
import com.example.model.VideoGenerationProgress
import com.example.model.VideoResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates real playable H.264/AAC MP4 videos on device using Canvas + MediaCodec + MediaMuxer
 * with smooth Ken Burns camera motion, crossfade scene transitions, golden dust motes,
 * curling steam wisps, and synthesized ASMR ambient audio.
 */
object AsmrVideoEncoder {

    private const val VIDEO_MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val AUDIO_MIME = MediaFormat.MIMETYPE_AUDIO_AAC
    private const val ENCODER_TIMEOUT_US = 10_000L

    data class ExportRequest(
        val title: String,
        val scenes: List<ScenePrompt>,
        val sceneDurationSeconds: Int,
        val resolution: VideoResolution,
        val aspectRatio: AspectRatio,
        val fps: VideoFps,
        val includeAmbientAudio: Boolean,
        val ambientProfile: AmbientProfile
    )

    private data class DustMote(
        val baseX: Float,
        val baseY: Float,
        val speedY: Float,
        val driftX: Float,
        val phase: Float,
        val radiusFraction: Float,
        val alpha: Int
    )

    private data class SteamWisp(
        val baseX: Float,
        val baseY: Float,
        val speedY: Float,
        val phase: Float,
        val radiusFraction: Float
    )

    suspend fun generateMp4(
        context: Context,
        request: ExportRequest,
        onProgress: (VideoGenerationProgress) -> Unit
    ): Result<ExportedVideoRecord> = withContext(Dispatchers.Default) {
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = request.title
            .replace(Regex("[^a-zA-Z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifEmpty { "ASMR_Video" }
        val stamp = System.currentTimeMillis()
        val tempVideoFile = File(context.cacheDir, "tmp_vid_$stamp.mp4")
        val tempAudioFile = File(context.cacheDir, "tmp_aud_$stamp.m4a")
        val finalFile = File(exportsDir, "${safeName}_$stamp.mp4")

        val requestedDims = request.resolution.dimensionsFor(request.aspectRatio)
        // Align to multiples of 16 for universal MediaCodec compatibility
        val width = (requestedDims.first / 16) * 16
        val height = (requestedDims.second / 16) * 16
        val encodeFps = request.fps.value.coerceIn(24, 30) // smooth 30fps internal cadence for fast mobile encoding
        val totalSeconds = request.scenes.size * request.sceneDurationSeconds
        val totalFrames = totalSeconds * encodeFps

        val loadedBitmaps = mutableMapOf<String, Bitmap>()

        try {
            onProgress(
                VideoGenerationProgress(
                    isGenerating = true,
                    progress = 0.02f,
                    statusText = "Loading scene artwork…",
                    currentScene = 1,
                    totalScenes = request.scenes.size
                )
            )

            request.scenes.forEach { scene ->
                currentCoroutineContext().ensureActive()
                val key = scene.customPhotoUri ?: "res_${scene.fallbackDrawableRes}"
                if (!loadedBitmaps.containsKey(key)) {
                    val bmp = loadScaledBitmap(
                        context = context,
                        photoUri = scene.customPhotoUri,
                        drawableRes = scene.fallbackDrawableRes,
                        targetW = width,
                        targetH = height
                    )
                    if (bmp != null) loadedBitmaps[key] = bmp
                }
            }

            // Step 1: Encode video track
            val actualDims = encodeVideoTrack(
                outputFile = tempVideoFile,
                width = width,
                height = height,
                fps = encodeFps,
                sceneDurationSec = request.sceneDurationSeconds,
                request = request,
                bitmaps = loadedBitmaps,
                onProgress = onProgress
            )

            currentCoroutineContext().ensureActive()

            // Step 2: Encode optional ASMR ambient audio track
            var audioReady = false
            if (request.includeAmbientAudio) {
                onProgress(
                    VideoGenerationProgress(
                        isGenerating = true,
                        progress = 0.84f,
                        statusText = "Synthesizing ${request.ambientProfile.displayName} audio…",
                        currentScene = request.scenes.size,
                        totalScenes = request.scenes.size
                    )
                )
                audioReady = runCatching {
                    encodeAmbientAudioTrack(
                        outputFile = tempAudioFile,
                        durationSeconds = totalSeconds,
                        profile = request.ambientProfile
                    )
                    true
                }.getOrDefault(false)
            }

            currentCoroutineContext().ensureActive()

            // Step 3: Mux final MP4 with exact monotonic frame timestamps
            onProgress(
                VideoGenerationProgress(
                    isGenerating = true,
                    progress = 0.94f,
                    statusText = "Finalizing MP4 video…",
                    currentScene = request.scenes.size,
                    totalScenes = request.scenes.size
                )
            )

            muxFinalMp4(
                videoFile = tempVideoFile,
                audioFile = if (audioReady && tempAudioFile.exists()) tempAudioFile else null,
                outputFile = finalFile,
                fps = encodeFps,
                totalFrames = totalFrames
            )

            val record = ExportedVideoRecord(
                id = UUID.randomUUID().toString(),
                title = request.title.trim().ifEmpty { "Cozy Kitchen ASMR" },
                filePath = finalFile.absolutePath,
                resolutionLabel = "${actualDims.second}p",
                aspectLabel = request.aspectRatio.shortLabel,
                fps = request.fps.value,
                sceneCount = request.scenes.size,
                totalDurationSeconds = totalSeconds,
                hasAmbientAudio = audioReady,
                ambientName = request.ambientProfile.displayName,
                fileSizeBytes = finalFile.length(),
                createdAtMillis = System.currentTimeMillis(),
                thumbnailUri = request.scenes.firstOrNull()?.customPhotoUri
            )

            Result.success(record)
        } catch (t: Throwable) {
            finalFile.delete()
            Result.failure(t)
        } finally {
            tempVideoFile.delete()
            tempAudioFile.delete()
            loadedBitmaps.values.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private suspend fun encodeVideoTrack(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int,
        sceneDurationSec: Int,
        request: ExportRequest,
        bitmaps: Map<String, Bitmap>,
        onProgress: (VideoGenerationProgress) -> Unit
    ): Pair<Int, Int> {
        val candidateSizes = listOf(
            width to height,
            ((width * 2 / 3) / 16) * 16 to ((height * 2 / 3) / 16) * 16
        ).filter { it.first >= 320 && it.second >= 320 }.distinct()

        var encoder: MediaCodec? = null
        var chosenSize = candidateSizes.first()
        var lastError: Exception? = null

        for ((w, h) in candidateSizes) {
            try {
                val codec = MediaCodec.createEncoderByType(VIDEO_MIME)
                val bitRate = (w * h * 4).coerceIn(1_800_000, 6_000_000)
                val format = MediaFormat.createVideoFormat(VIDEO_MIME, w, h).apply {
                    setInteger(
                        MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                    setInteger(
                        MediaFormat.KEY_PROFILE,
                        MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                    }
                }
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoder = codec
                chosenSize = w to h
                break
            } catch (e: Exception) {
                lastError = e
            }
        }

        val codec = encoder ?: throw (lastError ?: IllegalStateException("No H.264 encoder available"))
        val encW = chosenSize.first
        val encH = chosenSize.second
        val surface = codec.createInputSurface()
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        val bufferInfo = MediaCodec.BufferInfo()
        var trackIndex = -1
        var muxerStarted = false

        val totalSceneFrames = sceneDurationSec * fps
        val totalFrames = request.scenes.size * totalSceneFrames
        val crossfadeFrames = (fps * 0.45f).toInt().coerceAtMost(totalSceneFrames / 3)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val matrix = Matrix()
        val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(242, 255, 247, 240)
            textAlign = Paint.Align.CENTER
            textSize = encH * 0.056f
            setShadowLayer(12f, 0f, 3f, Color.argb(140, 43, 29, 26))
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 232, 200)
            textAlign = Paint.Align.CENTER
            textSize = encH * 0.028f
            setShadowLayer(8f, 0f, 2f, Color.argb(140, 43, 29, 26))
        }

        val rng = Random(1234)
        val dustMotes = List(22) {
            DustMote(
                baseX = rng.nextFloat(),
                baseY = rng.nextFloat(),
                speedY = 0.02f + rng.nextFloat() * 0.045f,
                driftX = 0.015f + rng.nextFloat() * 0.025f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radiusFraction = 0.0025f + rng.nextFloat() * 0.0045f,
                alpha = 55 + rng.nextInt(95)
            )
        }
        val steamWisps = List(6) {
            SteamWisp(
                baseX = 0.40f + rng.nextFloat() * 0.34f,
                baseY = 0.72f + rng.nextFloat() * 0.14f,
                speedY = 0.06f + rng.nextFloat() * 0.05f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radiusFraction = 0.045f + rng.nextFloat() * 0.045f
            )
        }

        val vignetteShader = RadialGradient(
            encW * 0.5f,
            encH * 0.45f,
            encW.coerceAtLeast(encH) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.argb(68, 43, 29, 26)),
            floatArrayOf(0.55f, 1.0f),
            Shader.TileMode.CLAMP
        )
        val warmRayShader = LinearGradient(
            0f, 0f, encW * 0.7f, encH * 0.8f,
            intArrayOf(Color.argb(42, 255, 214, 128), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
        val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val sceneRect = RectF(0f, 0f, encW.toFloat(), encH.toFloat())

        try {
            codec.start()

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec.signalEndOfInputStream()
                while (true) {
                    val outputIndex = codec.dequeueOutputBuffer(bufferInfo, ENCODER_TIMEOUT_US)
                    if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outputIndex >= 0) {
                        val encodedData = codec.getOutputBuffer(outputIndex)
                        if (encodedData != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            muxerStarted
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }

            for (frameIndex in 0 until totalFrames) {
                if (frameIndex % 10 == 0) currentCoroutineContext().ensureActive()

                val sceneIdx = frameIndex / totalSceneFrames
                val localFrame = frameIndex % totalSceneFrames
                val sceneProgress = localFrame.toFloat() / (totalSceneFrames - 1).coerceAtLeast(1)
                val globalTimeSec = frameIndex.toFloat() / fps

                val currentScene = request.scenes[sceneIdx]
                val currentKey = currentScene.customPhotoUri ?: "res_${currentScene.fallbackDrawableRes}"
                val currentBmp = bitmaps[currentKey]

                val canvas = surface.lockCanvas(null)
                try {
                    canvas.drawColor(Color.rgb(43, 29, 26))
                    if (currentBmp != null) {
                        paint.alpha = 255
                        drawKenBurns(
                            canvas = canvas,
                            bitmap = currentBmp,
                            canvasW = encW.toFloat(),
                            canvasH = encH.toFloat(),
                            progress = sceneProgress,
                            motion = currentScene.motionType,
                            matrix = matrix,
                            paint = paint
                        )
                    }

                    // Crossfade in from previous scene
                    if (sceneIdx > 0 && localFrame < crossfadeFrames) {
                        val prevScene = request.scenes[sceneIdx - 1]
                        val prevKey = prevScene.customPhotoUri ?: "res_${prevScene.fallbackDrawableRes}"
                        val prevBmp = bitmaps[prevKey]
                        if (prevBmp != null) {
                            val alpha = ((1f - localFrame.toFloat() / crossfadeFrames) * 255f).toInt().coerceIn(0, 255)
                            paint.alpha = alpha
                            drawKenBurns(
                                canvas = canvas,
                                bitmap = prevBmp,
                                canvasW = encW.toFloat(),
                                canvasH = encH.toFloat(),
                                progress = 1f,
                                motion = prevScene.motionType,
                                matrix = matrix,
                                paint = paint
                            )
                            paint.alpha = 255
                        }
                    }

                    // Warm sunbeam wash
                    overlayPaint.shader = warmRayShader
                    canvas.drawRect(sceneRect, overlayPaint)

                    // Curling translucent steam wisps
                    overlayPaint.shader = null
                    steamWisps.forEach { wisp ->
                        val cycle = (globalTimeSec * wisp.speedY + wisp.phase / (2f * PI.toFloat())) % 1f
                        val x = (wisp.baseX + sin(globalTimeSec * 0.9f + wisp.phase) * 0.03f) * encW
                        val y = (wisp.baseY - cycle * 0.42f) * encH
                        val r = (wisp.radiusFraction * (0.7f + cycle * 0.9f)) * encW.coerceAtMost(encH)
                        val alpha = (sin(cycle * PI.toFloat()) * 32f).toInt().coerceIn(0, 38)
                        particlePaint.color = Color.argb(alpha, 255, 250, 242)
                        canvas.drawCircle(x, y, r, particlePaint)
                    }

                    // Floating golden sunlight dust motes
                    dustMotes.forEach { mote ->
                        val cycle = (globalTimeSec * mote.speedY + mote.baseY) % 1f
                        val x = (mote.baseX + sin(globalTimeSec * 0.7f + mote.phase) * mote.driftX) * encW
                        val y = (1f - cycle) * encH
                        val r = mote.radiusFraction * encW.coerceAtMost(encH)
                        val twinkle = (0.6f + 0.4f * cos(globalTimeSec * 1.5f + mote.phase))
                        particlePaint.color = Color.argb((mote.alpha * twinkle).toInt(), 255, 232, 168)
                        canvas.drawCircle(x, y, r, particlePaint)
                    }

                    // Cozy soft vignette
                    overlayPaint.shader = vignetteShader
                    canvas.drawRect(sceneRect, overlayPaint)
                    overlayPaint.shader = null

                    // Gentle opening title card fade on Scene 1
                    if (sceneIdx == 0 && globalTimeSec < 3.6f) {
                        val titleAlpha = when {
                            globalTimeSec < 0.7f -> globalTimeSec / 0.7f
                            globalTimeSec > 2.8f -> ((3.6f - globalTimeSec) / 0.8f).coerceIn(0f, 1f)
                            else -> 1f
                        }
                        textPaint.alpha = (titleAlpha * 245).toInt()
                        subtitlePaint.alpha = (titleAlpha * 215).toInt()
                        val displayTitle = request.title.trim().ifEmpty { "Cozy Kitchen ASMR" }
                        canvas.drawText(displayTitle, encW * 0.5f, encH * 0.48f, textPaint)
                        canvas.drawText(
                            "${request.scenes.size} Scenes • ${request.ambientProfile.displayName}",
                            encW * 0.5f,
                            encH * 0.55f,
                            subtitlePaint
                        )
                    }

                    // Subtle fade-out to warm espresso at end
                    val framesLeft = totalFrames - 1 - frameIndex
                    if (framesLeft < fps / 2) {
                        val outAlpha = ((1f - framesLeft.toFloat() / (fps / 2)) * 255f).toInt().coerceIn(0, 255)
                        canvas.drawColor(Color.argb(outAlpha, 43, 29, 26))
                    }
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)

                if (frameIndex % 6 == 0 || frameIndex == totalFrames - 1) {
                    val fraction = 0.05f + 0.77f * (frameIndex + 1).toFloat() / totalFrames
                    onProgress(
                        VideoGenerationProgress(
                            isGenerating = true,
                            progress = fraction,
                            statusText = "Rendering Scene ${sceneIdx + 1}/${request.scenes.size}…",
                            currentScene = sceneIdx + 1,
                            totalScenes = request.scenes.size
                        )
                    )
                }
            }

            drainEncoder(endOfStream = true)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { surface.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }

        return chosenSize
    }

    private fun drawKenBurns(
        canvas: Canvas,
        bitmap: Bitmap,
        canvasW: Float,
        canvasH: Float,
        progress: Float,
        motion: KenBurnsMotion,
        matrix: Matrix,
        paint: Paint
    ) {
        val eased = 0.5f - 0.5f * cos(progress * PI.toFloat())
        val baseScale = maxOf(canvasW / bitmap.width.toFloat(), canvasH / bitmap.height.toFloat())

        val (scaleMult, txNorm, tyNorm) = when (motion) {
            KenBurnsMotion.ZOOM_IN -> Triple(1.03f + 0.11f * eased, 0f, 0f)
            KenBurnsMotion.ZOOM_OUT -> Triple(1.14f - 0.11f * eased, 0f, 0f)
            KenBurnsMotion.PAN_LEFT_TO_RIGHT -> Triple(1.12f, -0.045f + 0.09f * eased, 0f)
            KenBurnsMotion.PAN_RIGHT_TO_LEFT -> Triple(1.12f, 0.045f - 0.09f * eased, 0f)
            KenBurnsMotion.GENTLE_RISE -> Triple(1.11f, 0f, 0.035f - 0.07f * eased)
        }

        val finalScale = baseScale * scaleMult
        val drawnW = bitmap.width * finalScale
        val drawnH = bitmap.height * finalScale
        val dx = (canvasW - drawnW) * 0.5f + txNorm * canvasW
        val dy = (canvasH - drawnH) * 0.5f + tyNorm * canvasH

        matrix.reset()
        matrix.postScale(finalScale, finalScale)
        matrix.postTranslate(dx, dy)
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    private suspend fun encodeAmbientAudioTrack(
        outputFile: File,
        durationSeconds: Int,
        profile: AmbientProfile
    ) {
        val sampleRate = AmbientAudioEngine.SAMPLE_RATE
        val totalSamples = durationSeconds.toLong() * sampleRate
        val fadeSamples = (sampleRate * 1.4).toLong().coerceAtMost(totalSamples / 4)
        val synth = AmbientAudioEngine.Synthesizer(profile)

        val format = MediaFormat.createAudioFormat(AUDIO_MIME, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        val codec = MediaCodec.createEncoderByType(AUDIO_MIME)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val bufferInfo = MediaCodec.BufferInfo()
        var trackIndex = -1
        var muxerStarted = false

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val pcmChunk = ShortArray(1024)
            var samplesSubmitted = 0L
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(ENCODER_TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val remaining = (totalSamples - samplesSubmitted).coerceAtLeast(0L)
                        if (remaining == 0L) {
                            codec.queueInputBuffer(
                                inIdx, 0, 0,
                                samplesSubmitted * 1_000_000L / sampleRate,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val toGen = minOf(pcmChunk.size.toLong(), remaining).toInt()
                            val subBuf = if (toGen == pcmChunk.size) pcmChunk else ShortArray(toGen)
                            synth.fillBuffer(subBuf, fadeSamples, totalSamples)
                            for (s in subBuf) {
                                inBuf.put((s.toInt() and 0xFF).toByte())
                                inBuf.put(((s.toInt() shr 8) and 0xFF).toByte())
                            }
                            val ptsUs = samplesSubmitted * 1_000_000L / sampleRate
                            codec.queueInputBuffer(inIdx, 0, toGen * 2, ptsUs, 0)
                            samplesSubmitted += toGen
                            if (samplesSubmitted % (sampleRate * 5) == 0L) {
                                currentCoroutineContext().ensureActive()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, ENCODER_TIMEOUT_US)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        muxerStarted
                    ) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun muxFinalMp4(
        videoFile: File,
        audioFile: File?,
        outputFile: File,
        fps: Int,
        totalFrames: Int
    ) {
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val vidExtractor = MediaExtractor()
        val audExtractor = if (audioFile != null) MediaExtractor() else null

        try {
            vidExtractor.setDataSource(videoFile.absolutePath)
            val vidSrcTrack = findTrack(vidExtractor, "video/")
                ?: throw IllegalStateException("Encoded video track missing")
            vidExtractor.selectTrack(vidSrcTrack)
            val vidDstTrack = muxer.addTrack(vidExtractor.getTrackFormat(vidSrcTrack))

            var audSrcTrack = -1
            var audDstTrack = -1
            if (audExtractor != null && audioFile != null) {
                audExtractor.setDataSource(audioFile.absolutePath)
                audSrcTrack = findTrack(audExtractor, "audio/") ?: -1
                if (audSrcTrack >= 0) {
                    audExtractor.selectTrack(audSrcTrack)
                    audDstTrack = muxer.addTrack(audExtractor.getTrackFormat(audSrcTrack))
                }
            }

            muxer.start()

            val copyBuffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()
            val frameDurationUs = 1_000_000L / fps
            var videoFrameIdx = 0L

            while (true) {
                val sampleSize = vidExtractor.readSampleData(copyBuffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.flags = vidExtractor.sampleFlags
                // Assign exact monotonic PTS so duration matches SceneCount * SceneDuration precisely
                info.presentationTimeUs = videoFrameIdx.coerceAtMost(totalFrames.toLong()) * frameDurationUs
                muxer.writeSampleData(vidDstTrack, copyBuffer, info)
                videoFrameIdx++
                vidExtractor.advance()
            }

            if (audExtractor != null && audDstTrack >= 0) {
                var lastPts = -1L
                while (true) {
                    val sampleSize = audExtractor.readSampleData(copyBuffer, 0)
                    if (sampleSize < 0) break
                    val pts = audExtractor.sampleTime
                    info.offset = 0
                    info.size = sampleSize
                    info.flags = audExtractor.sampleFlags
                    info.presentationTimeUs = if (pts <= lastPts) lastPts + 1024L else pts
                    lastPts = info.presentationTimeUs
                    muxer.writeSampleData(audDstTrack, copyBuffer, info)
                    audExtractor.advance()
                }
            }
        } finally {
            runCatching { vidExtractor.release() }
            runCatching { audExtractor?.release() }
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun findTrack(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }

    private fun loadScaledBitmap(
        context: Context,
        photoUri: String?,
        drawableRes: Int,
        targetW: Int,
        targetH: Int
    ): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (photoUri != null) {
                context.contentResolver.openInputStream(Uri.parse(photoUri))?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
            } else {
                BitmapFactory.decodeResource(context.resources, drawableRes, bounds)
            }

            val reqMax = maxOf(targetW, targetH)
            var inSample = 1
            while (bounds.outWidth / inSample > reqMax * 2 || bounds.outHeight / inSample > reqMax * 2) {
                inSample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            if (photoUri != null) {
                context.contentResolver.openInputStream(Uri.parse(photoUri))?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } else {
                BitmapFactory.decodeResource(context.resources, drawableRes, opts)
            }
        }.getOrNull()
    }

    /**
     * Copies an internal exported MP4 to the public Movies/ASMR Professional gallery folder
     * without requiring broad storage permissions (uses MediaStore on Android 10+).
     */
    suspend fun saveToGallery(context: Context, record: ExportedVideoRecord): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val srcFile = File(record.filePath)
                require(srcFile.exists()) { "Video file not found." }

                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "${record.title.replace(" ", "_")}_${record.id.take(6)}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ASMR Professional")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }

                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }

                val uri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry.")

                resolver.openOutputStream(uri)?.use { out ->
                    srcFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Could not open MediaStore output stream.")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            }
        }
}

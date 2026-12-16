package com.example.media

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Surface
import com.example.data.model.VideoOverview
import com.example.data.model.VideoScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

object StudyVideoExporter {

    private const val WIDTH = 1280
    private const val HEIGHT = 720
    private const val FPS = 10
    private const val BIT_RATE = 2_200_000
    private const val TIMEOUT_US = 10_000L

    private val SCENE_GRADIENTS = listOf(
        0xFF141B33.toInt() to 0xFF2D4FE0.toInt(),
        0xFF0E2926.toInt() to 0xFF148F6B.toInt(),
        0xFF2B1B14.toInt() to 0xFFD96B27.toInt(),
        0xFF1D1836.toInt() to 0xFF6B4FE0.toInt()
    )

    suspend fun exportVideoOverviewToUri(
        context: Context,
        overview: VideoOverview,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.cacheDir, "studypulse_overviews").apply { mkdirs() }
            val tempMp4 = File(outDir, "video_${System.currentTimeMillis()}.mp4")
            try {
                encodeSlideshowMp4(overview, tempMp4)
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    tempMp4.inputStream().use { input -> input.copyTo(out) }
                    out.flush()
                } ?: error("Unable to open destination video file.")
            } finally {
                runCatching { tempMp4.delete() }
            }
            Unit
        }
    }

    private fun encodeSlideshowMp4(overview: VideoOverview, outputFile: File) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var inputSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()

            val frameDurationUs = 1_000_000L / FPS
            var muxedFrameIndex = 0L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                while (true) {
                    val status = encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    if (status == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (status >= 0) {
                        val encodedData: ByteBuffer = encoder.getOutputBuffer(status)
                            ?: error("Encoder output buffer was null")
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size > 0 && muxerStarted) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            bufferInfo.presentationTimeUs = muxedFrameIndex * frameDurationUs
                            muxedFrameIndex++
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(status, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }

            val scenes = overview.scenes
            val sceneDurationsMs = scenes.indices.map { idx ->
                if (overview.sceneStartMs.size == scenes.size && overview.totalDurationMs > 0L) {
                    val start = overview.sceneStartMs[idx]
                    val end = if (idx + 1 < scenes.size) overview.sceneStartMs[idx + 1] else overview.totalDurationMs
                    (end - start).coerceAtLeast(3_000L)
                } else {
                    (scenes[idx].durationSeconds * 1000L).coerceAtLeast(4_000L)
                }
            }

            var globalFrame = 0L
            scenes.forEachIndexed { idx, scene ->
                val framesForScene = ((sceneDurationsMs[idx] * FPS) / 1000L).coerceIn(20L, 180L).toInt()
                for (f in 0 until framesForScene) {
                    val progress = f.toFloat() / (framesForScene - 1).coerceAtLeast(1).toFloat()
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        drawSceneFrame(
                            canvas = canvas,
                            overviewTitle = overview.title,
                            scene = scene,
                            sceneIndex = idx,
                            totalScenes = scenes.size,
                            progress = progress
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drainEncoder(endOfStream = false)
                    globalFrame++
                }
            }

            drainEncoder(endOfStream = true)
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun drawSceneFrame(
        canvas: Canvas,
        overviewTitle: String,
        scene: VideoScene,
        sceneIndex: Int,
        totalScenes: Int,
        progress: Float
    ) {
        val (cStart, cEnd) = SCENE_GRADIENTS[scene.accentIndex.coerceIn(0, SCENE_GRADIENTS.lastIndex)]
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
                cStart, cEnd, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        // Subtle decorative circles
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(26, 255, 255, 255)
        }
        canvas.drawCircle(WIDTH * 0.88f, HEIGHT * 0.2f, 210f, orbPaint)
        canvas.drawCircle(WIDTH * 0.10f, HEIGHT * 0.85f, 150f, orbPaint)

        val margin = 64f
        val topBarY = 52f

        // Header chip: Scene X of Y + visualType
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(margin, topBarY, margin + 270f, topBarY + 38f), 19f, 19f, badgePaint)

        val chipTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            "SCENE ${sceneIndex + 1}/$totalScenes  •  ${scene.visualType}",
            margin + 18f,
            topBarY + 26f,
            chipTextPaint
        )

        val titleRightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val clippedTitle = if (overviewTitle.length > 42) overviewTitle.take(40) + "…" else overviewTitle
        val titleWidth = titleRightPaint.measureText(clippedTitle)
        canvas.drawText(clippedTitle, WIDTH - margin - titleWidth, topBarY + 26f, titleRightPaint)

        // Scene Heading
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val headingLayout = StaticLayout.Builder.obtain(
            scene.heading, 0, scene.heading.length, headingPaint, (WIDTH - margin * 2).toInt()
        ).build()
        canvas.save()
        canvas.translate(margin, 114f)
        headingLayout.draw(canvas)
        canvas.restore()

        var cursorY = 128f + headingLayout.height

        // Highlight Callout Pill
        if (scene.highlightCallout.isNotBlank()) {
            val calloutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(56, 255, 255, 255)
            }
            val calloutTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFE082.toInt()
                textSize = 22f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val boxW = (calloutTextPaint.measureText(scene.highlightCallout) + 44f).coerceAtMost(WIDTH - margin * 2)
            canvas.drawRoundRect(RectF(margin, cursorY, margin + boxW, cursorY + 46f), 14f, 14f, calloutPaint)
            canvas.drawText(scene.highlightCallout, margin + 22f, cursorY + 31f, calloutTextPaint)
            cursorY += 68f
        }

        // Visual Bullets Cards
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(36, 255, 255, 255)
        }
        val bulletTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF90CAF9.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val maxBulletAreaBottom = HEIGHT - 155f
        scene.visualBullets.take(3).forEachIndexed { bIdx, bullet ->
            if (cursorY + 60f > maxBulletAreaBottom) return@forEachIndexed
            val bLayout = StaticLayout.Builder.obtain(
                bullet, 0, bullet.length, bulletTextPaint, (WIDTH - margin * 2 - 90).toInt()
            ).build()
            val cardH = bLayout.height + 24f
            canvas.drawRoundRect(RectF(margin, cursorY, WIDTH - margin, cursorY + cardH), 16f, 16f, cardPaint)
            canvas.drawText("${bIdx + 1}", margin + 22f, cursorY + 34f, numPaint)
            canvas.save()
            canvas.translate(margin + 56f, cursorY + 12f)
            bLayout.draw(canvas)
            canvas.restore()
            cursorY += cardH + 12f
        }

        // Bottom Narration Caption Banner
        val captionBarTop = HEIGHT - 126f
        val captionBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 10, 14, 24)
        }
        canvas.drawRoundRect(
            RectF(margin, captionBarTop, WIDTH - margin, HEIGHT - 34f),
            16f,
            16f,
            captionBg
        )
        val captionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 244, 242, 236)
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val captionLayout = StaticLayout.Builder.obtain(
            scene.narration, 0, scene.narration.length, captionPaint, (WIDTH - margin * 2 - 36).toInt()
        ).setMaxLines(2).build()
        canvas.save()
        canvas.translate(margin + 18f, captionBarTop + 14f)
        captionLayout.draw(canvas)
        canvas.restore()

        // Scene progress bar at bottom edge
        val trackY = HEIGHT - 16f
        val trackPaint = Paint().apply { color = Color.argb(60, 255, 255, 255) }
        val fillPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(margin, trackY, WIDTH - margin, trackY + 5f, trackPaint)
        val filledEnd = margin + ((WIDTH - margin * 2) * progress.coerceIn(0f, 1f))
        canvas.drawRect(margin, trackY, filledEnd, trackY + 5f, fillPaint)
    }
}

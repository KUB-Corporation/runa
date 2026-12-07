package com.kubcorporation.runa

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

object RunaShareCardRenderer {

    fun shareSchedule(
        context: Context,
        queue: String,
        dayKey: RunaTimelineModel.DayKey,
        schedule: RunaTimelineModel.DaySchedule
    ) {
        val intervalsText = if (schedule.published && schedule.intervals.isNotEmpty()) {
            schedule.intervals.joinToString("\n") { item ->
                "${RunaTimelineModel.formatTime(item.start)}–${RunaTimelineModel.formatTime(item.end, item.end == 1440)} ${item.status.label}"
            }
        } else {
            "Немає даних"
        }
        val text = listOf(
            "Runa — черга $queue",
            "${dayKey.label}, ${schedule.date}",
            intervalsText,
            "Джерело: Хмельницькобленерго"
        ).joinToString("\n")

        try {
            val bitmap = renderCardBitmap(queue, dayKey, schedule)
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val imageFile = File(sharedDir, "runa-schedule.png")
            FileOutputStream(imageFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Runa — графік")
                putExtra(Intent.EXTRA_TEXT, text)
                clipData = ClipData.newRawUri("Runa Schedule", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Поділитися графіком").apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
            shareTextFallback(context, text)
        }
    }

    private fun shareTextFallback(context: Context, text: String) {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Runa — графік")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(sendIntent, "Поділитися графіком").apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
        }
    }

    private fun renderCardBitmap(
        queue: String,
        dayKey: RunaTimelineModel.DayKey,
        schedule: RunaTimelineModel.DaySchedule
    ): Bitmap {
        val intervals = if (schedule.published) schedule.intervals else emptyList()
        val cols = if (intervals.size >= 2) 2 else 1
        val rowsCount = max(1, ceil(intervals.size / cols.toDouble()).toInt())
        val rowH = 44f
        val rowGap = 8f
        val listH = if (intervals.isNotEmpty()) rowsCount * rowH + (rowsCount - 1) * rowGap else 48f

        val w = 540f
        val outerPad = 18f
        val innerPad = 24f
        val cardW = w - outerPad * 2f
        val innerW = cardW - innerPad * 2f
        val cardX = outerPad
        val cardY = outerPad

        val headerH = 52f
        val statusH = 62f
        val timelineBlockH = 104f
        val listHeaderH = 28f
        val footerH = 38f
        val cardH = innerPad + headerH + 16f + statusH + 18f + timelineBlockH + 14f + listHeaderH + listH + 18f + footerH + innerPad
        val h = outerPad * 2f + cardH

        val scale = 2f
        val bitmap = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Background
        paint.color = Color.parseColor("#0F0F11")
        canvas.drawRect(0f, 0f, w, h, paint)

        // Main Card
        val cardRect = RectF(cardX, cardY, cardX + cardW, cardY + cardH)
        paint.color = Color.parseColor("#161619")
        canvas.drawRoundRect(cardRect, 22f, 22f, paint)
        strokePaint.color = Color.argb(41, 249, 209, 133)
        strokePaint.strokeWidth = 1f
        canvas.drawRoundRect(cardRect, 22f, 22f, strokePaint)

        val leftX = cardX + innerPad
        var y = cardY + innerPad

        // Vector logo
        drawRunaVectorLogo(canvas, leftX, y, 40f)

        paint.color = Color.parseColor("#EAE6DF")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 21f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("Runa", leftX + 52f, y + 20f, paint)

        paint.color = Color.parseColor("#7C776E")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.textSize = 11f
        canvas.drawText("Хмельницька область", leftX + 52f, y + 36f, paint)

        val queueLabel = "Черга $queue"
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 13f
        val qWidth = paint.measureText(queueLabel) + 22f
        val qX = leftX + innerW - qWidth
        val qRect = RectF(qX, y + 1f, qX + qWidth, y + 27f)
        paint.color = Color.argb(36, 221, 163, 90)
        canvas.drawRoundRect(qRect, 8f, 8f, paint)
        strokePaint.color = Color.argb(92, 221, 163, 90)
        canvas.drawRoundRect(qRect, 8f, 8f, strokePaint)

        paint.color = Color.parseColor("#DDA35A")
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(queueLabel, qX + qWidth / 2f, y + 18f, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#B4AEA4")
        paint.textSize = 11f
        canvas.drawText("${dayKey.label} · ${schedule.date}", leftX + innerW, y + 42f, paint)
        paint.textAlign = Paint.Align.LEFT

        y += headerH + 16f

        // Status strip
        val onMinutes = intervals.filter { it.status == RunaTimelineModel.SlotStatus.ON }.sumOf { it.end - it.start }
        val offMinutes = intervals.filter {
            it.status == RunaTimelineModel.SlotStatus.OFF || it.status == RunaTimelineModel.SlotStatus.POSSIBLE
        }.sumOf { it.end - it.start }

        var statusTitle = if (schedule.published) "Розклад опубліковано" else "Графік ще не опубліковано"
        var statusColor = Color.parseColor("#7C776E")
        var powerOnClock: String? = null
        val minuteNow = RunaTimelineModel.currentKyivMinute()

        if (schedule.published && dayKey == RunaTimelineModel.DayKey.TODAY) {
            val curr = intervals.firstOrNull { it.start <= minuteNow && minuteNow < it.end }
            if (curr != null) {
                statusTitle = curr.status.label
                statusColor = when (curr.status) {
                    RunaTimelineModel.SlotStatus.ON -> Color.parseColor("#58B478")
                    RunaTimelineModel.SlotStatus.OFF -> Color.parseColor("#D95F52")
                    RunaTimelineModel.SlotStatus.POSSIBLE -> Color.parseColor("#DDA35A")
                    RunaTimelineModel.SlotStatus.UNKNOWN -> Color.parseColor("#7C776E")
                }
                if (curr.status == RunaTimelineModel.SlotStatus.OFF && curr.end < 1440) {
                    powerOnClock = RunaTimelineModel.formatTime(curr.end, false)
                }
            }
        }

        val statusRect = RectF(leftX, y, leftX + innerW, y + statusH)
        paint.color = Color.parseColor("#1D1D22")
        canvas.drawRoundRect(statusRect, 14f, 14f, paint)
        strokePaint.color = Color.argb(28, 249, 209, 133)
        canvas.drawRoundRect(statusRect, 14f, 14f, strokePaint)

        paint.color = statusColor
        canvas.drawCircle(leftX + 18f, y + 23f, 5f, paint)

        paint.color = Color.parseColor("#EAE6DF")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 15f
        canvas.drawText(statusTitle, leftX + 32f, y + 28f, paint)

        if (powerOnClock != null) {
            val prefix = "Увімкнення о "
            paint.textSize = 12f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            val prefW = paint.measureText(prefix)
            paint.color = Color.parseColor("#B4AEA4")
            canvas.drawText(prefix, leftX + 32f, y + 48f, paint)
            paint.color = Color.parseColor("#58B478")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(powerOnClock, leftX + 32f + prefW, y + 48f, paint)
        } else if (schedule.published) {
            paint.color = Color.parseColor("#B4AEA4")
            paint.textSize = 12f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(
                "Зі світлом: ${RunaTimelineModel.formatDuration(onMinutes)}  ·  Без світла: ${RunaTimelineModel.formatDuration(offMinutes)}",
                leftX + 32f,
                y + 48f,
                paint
            )
        }

        if (schedule.published && powerOnClock != null) {
            paint.textAlign = Paint.Align.RIGHT
            paint.color = Color.parseColor("#B4AEA4")
            paint.textSize = 11f
            canvas.drawText(
                "+${RunaTimelineModel.formatDuration(onMinutes)} / -${RunaTimelineModel.formatDuration(offMinutes)}",
                leftX + innerW - 14f,
                y + 27f,
                paint
            )
            paint.textAlign = Paint.Align.LEFT
        }

        y += statusH + 18f

        // 24h scale header
        paint.color = Color.parseColor("#7C776E")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 10f
        canvas.drawText("24-ГОДИННА ШКАЛА", leftX, y + 10f, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("00 — 24", leftX + innerW, y + 10f, paint)
        paint.textAlign = Paint.Align.LEFT

        val visualSegments = if (schedule.published) {
            RunaTimelineModel.computeVisualSegments(intervals)
        } else {
            listOf(RunaTimelineModel.VisualSegment(0, 1440, RunaTimelineModel.SlotStatus.UNKNOWN, 0f, 1f))
        }

        val barY = y + 42f
        val barH = 26f
        val barRect = RectF(leftX, barY, leftX + innerW, barY + barH)
        val clipPath = android.graphics.Path().apply {
            addRoundRect(barRect, 13f, 13f, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        paint.color = Color.parseColor("#202026")
        canvas.drawRect(barRect, paint)

        for (seg in visualSegments) {
            val sx = leftX + innerW * seg.vStartFrac
            val sw = innerW * (seg.vEndFrac - seg.vStartFrac)
            paint.color = when (seg.status) {
                RunaTimelineModel.SlotStatus.ON -> Color.parseColor("#58B478")
                RunaTimelineModel.SlotStatus.OFF -> Color.parseColor("#D95F52")
                RunaTimelineModel.SlotStatus.POSSIBLE -> Color.parseColor("#DDA35A")
                RunaTimelineModel.SlotStatus.UNKNOWN -> Color.parseColor("#5E5B55")
            }
            canvas.drawRect(sx, barY, sx + sw + 0.5f, barY + barH, paint)
        }

        paint.color = Color.parseColor("#0F0F11")
        for (i in 1 until visualSegments.size) {
            val sx = leftX + innerW * visualSegments[i].vStartFrac
            canvas.drawRect(sx - 1f, barY, sx + 1f, barY + barH, paint)
        }
        canvas.restore()

        if (schedule.published && dayKey == RunaTimelineModel.DayKey.TODAY) {
            val frac = RunaTimelineModel.interpolateVisualFrac(visualSegments, minuteNow)
            val mx = leftX + innerW * frac
            paint.color = Color.parseColor("#0F0F11")
            canvas.drawRect(mx - 2f, barY - 4f, mx + 2f, barY + barH + 4f, paint)
            paint.color = Color.parseColor("#F9D185")
            canvas.drawRect(mx - 1f, barY - 4f, mx + 1f, barY + barH + 4f, paint)
        }

        // Boundary labels
        val bItems = RunaTimelineModel.buildBoundaryItems(visualSegments, schedule.published)
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val gapPx = 6f
        data class PlacedLabel(
            val item: RunaTimelineModel.BoundaryItem,
            val text: String,
            val left: Float,
            val right: Float
        )
        val bottomPlaced = mutableListOf<PlacedLabel>()
        val topPlaced = mutableListOf<PlacedLabel>()
        fun overlaps(row: List<PlacedLabel>, candL: Float, tw: Float): Boolean =
            row.any { candL < it.right + gapPx && candL + tw + gapPx > it.left }

        val orderedB = bItems.sortedWith(compareByDescending<RunaTimelineModel.BoundaryItem> { it.priority }.thenBy { it.minute })
        for (item in orderedB) {
            val txt = RunaTimelineModel.formatTime(item.minute, item.minute == 1440)
            val tw = paint.measureText(txt)
            val exactX = innerW * item.frac
            val centered = max(0f, min(innerW - tw, exactX - tw / 2f))
            if (!overlaps(bottomPlaced, centered, tw)) {
                bottomPlaced.add(PlacedLabel(item, txt, centered, centered + tw))
            } else if (!overlaps(topPlaced, centered, tw)) {
                topPlaced.add(PlacedLabel(item, txt, centered, centered + tw))
            }
        }

        for (p in bottomPlaced) {
            val tickX = leftX + innerW * p.item.frac
            paint.color = if (p.item.isPowerOn) Color.parseColor("#58B478") else Color.parseColor("#7C776E")
            canvas.drawRect(tickX - 0.5f, barY + barH + 2f, tickX + 0.5f, barY + barH + 6f, paint)
            paint.color = if (p.item.isPowerOn) Color.parseColor("#58B478") else Color.parseColor("#B4AEA4")
            canvas.drawText(p.text, leftX + p.left, barY + barH + 17f, paint)
        }
        for (p in topPlaced) {
            val tickX = leftX + innerW * p.item.frac
            paint.color = if (p.item.isPowerOn) Color.parseColor("#58B478") else Color.parseColor("#7C776E")
            canvas.drawRect(tickX - 0.5f, barY - 6f, tickX + 0.5f, barY - 2f, paint)
            paint.color = if (p.item.isPowerOn) Color.parseColor("#58B478") else Color.parseColor("#B4AEA4")
            canvas.drawText(p.text, leftX + p.left, barY - 10f, paint)
        }

        y += timelineBlockH + 14f

        // Intervals grid
        paint.color = Color.parseColor("#7C776E")
        paint.textSize = 10f
        canvas.drawText("ІНТЕРВАЛИ ДОБИ", leftX, y + 12f, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(RunaTimelineModel.formatIntervalCount(intervals.size), leftX + innerW, y + 12f, paint)
        paint.textAlign = Paint.Align.LEFT
        y += listHeaderH

        if (intervals.isEmpty()) {
            val emptyRect = RectF(leftX, y, leftX + innerW, y + 46f)
            paint.color = Color.parseColor("#1D1D22")
            canvas.drawRoundRect(emptyRect, 12f, 12f, paint)
            paint.color = Color.parseColor("#7C776E")
            paint.textSize = 12f
            canvas.drawText("Графік на цей день ще не опубліковано", leftX + 14f, y + 27f, paint)
            y += 48f
        } else {
            val colGap = 8f
            val cellW = if (cols == 2) (innerW - colGap) / 2f else innerW
            for ((i, item) in intervals.withIndex()) {
                val col = i % cols
                val row = i / cols
                val ix = leftX + col * (cellW + colGap)
                val iy = y + row * (rowH + rowGap)
                val cellRect = RectF(ix, iy, ix + cellW, iy + rowH)

                paint.color = if (item.status == RunaTimelineModel.SlotStatus.OFF) {
                    Color.argb(36, 217, 95, 82)
                } else {
                    Color.parseColor("#1D1D22")
                }
                canvas.drawRoundRect(cellRect, 11f, 11f, paint)

                strokePaint.color = if (item.status == RunaTimelineModel.SlotStatus.OFF) {
                    Color.argb(87, 217, 95, 82)
                } else {
                    Color.argb(26, 249, 209, 133)
                }
                canvas.drawRoundRect(cellRect, 11f, 11f, strokePaint)

                paint.color = when (item.status) {
                    RunaTimelineModel.SlotStatus.ON -> Color.parseColor("#58B478")
                    RunaTimelineModel.SlotStatus.OFF -> Color.parseColor("#D95F52")
                    RunaTimelineModel.SlotStatus.POSSIBLE -> Color.parseColor("#DDA35A")
                    RunaTimelineModel.SlotStatus.UNKNOWN -> Color.parseColor("#7C776E")
                }
                canvas.drawCircle(ix + 14f, iy + 22f, 3.5f, paint)

                paint.color = Color.parseColor("#EAE6DF")
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 12f
                canvas.drawText(
                    "${RunaTimelineModel.formatTime(item.start)} — ${RunaTimelineModel.formatTime(item.end, item.end == 1440)}",
                    ix + 24f,
                    iy + 19f,
                    paint
                )

                paint.color = Color.parseColor("#9E988E")
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                paint.textSize = 10f
                canvas.drawText(
                    "${RunaTimelineModel.formatDuration(item.end - item.start)} · ${item.status.label}",
                    ix + 24f,
                    iy + 34f,
                    paint
                )
            }
            y += listH
        }

        y += 18f
        paint.color = Color.argb(26, 249, 209, 133)
        canvas.drawRect(leftX, y, leftX + innerW, y + 1f, paint)

        paint.color = Color.parseColor("#7C776E")
        paint.textSize = 10f
        canvas.drawText("Джерело: Хмельницькобленерго", leftX, y + 22f, paint)
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#DDA35A")
        canvas.drawText("kub-corporation.github.io/runa", leftX + innerW, y + 22f, paint)

        return bitmap
    }

    private fun drawRunaVectorLogo(canvas: Canvas, x: Float, y: Float, size: Float) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F0F11") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(140, 221, 163, 90)
            strokeWidth = 1.25f
        }
        val rect = RectF(x, y, x + size, y + size)
        canvas.drawRoundRect(rect, size * 0.24f, size * 0.24f, bgPaint)
        canvas.drawRoundRect(rect, size * 0.24f, size * 0.24f, borderPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.65f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            shader = LinearGradient(
                0f, 3.2f, 0f, 20.8f,
                intArrayOf(
                    Color.parseColor("#F9D185"),
                    Color.parseColor("#DDA35A"),
                    Color.parseColor("#BD6E27")
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        canvas.save()
        canvas.translate(x, y)
        val s = size / 24f
        canvas.scale(s, s)

        val p = android.graphics.Path().apply {
            moveTo(12f, 3.2f); lineTo(12f, 20.8f)
            moveTo(9.4f, 7.2f); lineTo(12f, 3.2f); lineTo(14.6f, 7.2f); lineTo(9.4f, 7.2f)
            moveTo(9.4f, 17.5f); lineTo(12f, 20.8f); lineTo(14.6f, 17.5f)
            moveTo(9.5f, 9.6f); lineTo(14.5f, 14.4f)
            moveTo(14.5f, 9.6f); lineTo(9.5f, 14.4f)
            moveTo(5.6f, 5.4f); lineTo(5.6f, 18.4f); lineTo(8.6f, 15.2f); lineTo(8.6f, 8.6f); close()
            moveTo(18.4f, 5.4f); lineTo(18.4f, 18.4f); lineTo(15.4f, 15.2f); lineTo(15.4f, 8.6f); close()
        }
        canvas.drawPath(p, linePaint)
        canvas.restore()
    }
}

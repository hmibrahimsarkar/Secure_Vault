package com.example.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * SECURITY EXCEPTION NOTE:
 * Explicit exception to the "never write recovery key to disk" security rule:
 * This class renders the user's recovery key into a PDF document exclusively for:
 * 1. User-initiated physical printing (via a temporary file in cacheDir that is immediately
 *    deleted in PrintDocumentAdapter.onFinish() and on screen disposal), or
 * 2. Explicit user-confirmed PDF export to the public Downloads folder via MediaStore.
 * The recovery key is NEVER written to SharedPreferences, internal app files, persistent caches,
 * logs, analytics, or transmitted over any network.
 */
object RecoveryKeyDocument {

    // Standard A4 dimensions in points (72 points per inch)
    const val PAGE_WIDTH = 595
    const val PAGE_HEIGHT = 842

    /**
     * Renders a single A4 page PDF document with the recovery key and writes it
     * directly into the provided [outputStream].
     */
    fun writePdf(context: Context, formattedKey: String, outputStream: OutputStream) {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        drawDocumentContent(context, formattedKey, canvas)

        document.finishPage(page)
        document.writeTo(outputStream)
        document.close()
    }

    /**
     * Writes the PDF document to a temporary file at cacheDir/recovery_print.pdf for printing.
     * The temporary file is deleted in PrintDocumentAdapter.onFinish() and on screen dispose.
     */
    fun writeToCache(context: Context, formattedKey: String): File {
        val tempFile = File(context.cacheDir, "recovery_print.pdf")
        FileOutputStream(tempFile).use { out ->
            writePdf(context, formattedKey, out)
        }
        return tempFile
    }

    private fun drawDocumentContent(context: Context, formattedKey: String, canvas: Canvas) {
        val margin = 50f
        val contentWidth = PAGE_WIDTH - (2 * margin)
        var currentY = 70f

        // 1. App Title
        val appTitlePaint = Paint().apply {
            color = Color.rgb(20, 40, 70)
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val appTitle = context.getString(R.string.app_name)
        canvas.drawText(appTitle, margin, currentY, appTitlePaint)
        currentY += 26f

        // 2. Heading
        val headingPaint = Paint().apply {
            color = Color.rgb(35, 35, 35)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val heading = context.getString(R.string.recovery_key_title)
        canvas.drawText(heading, margin, currentY, headingPaint)
        currentY += 20f

        // 3. Export Date in ISO format
        val datePaint = Paint().apply {
            color = Color.rgb(105, 105, 105)
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            isAntiAlias = true
        }
        val isoDate = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date())
        val dateLabel = try {
            context.getString(R.string.export_date_label, isoDate)
        } catch (_: Exception) {
            "Export Date: $isoDate"
        }
        canvas.drawText(dateLabel, margin, currentY, datePaint)
        currentY += 25f

        // Divider
        val linePaint = Paint().apply {
            color = Color.rgb(220, 225, 230)
            strokeWidth = 1.5f
            isAntiAlias = true
        }
        canvas.drawLine(margin, currentY, PAGE_WIDTH - margin, currentY, linePaint)
        currentY += 30f

        // 4. Monospace Key Box
        val boxHeight = 150f
        val boxRect = RectF(margin, currentY, PAGE_WIDTH - margin, currentY + boxHeight)
        val boxBgPaint = Paint().apply {
            color = Color.rgb(246, 248, 252)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val boxBorderPaint = Paint().apply {
            color = Color.rgb(205, 215, 230)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            isAntiAlias = true
        }
        canvas.drawRoundRect(boxRect, 12f, 12f, boxBgPaint)
        canvas.drawRoundRect(boxRect, 12f, 12f, boxBorderPaint)

        // Monospace text paint
        val keyPaint = Paint().apply {
            color = Color.rgb(12, 32, 64)
            textSize = 14f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.08f
            isAntiAlias = true
        }

        // Format key into groups of 4 chunks per line so it prints cleanly without clipping
        val chunks = formattedKey.split("-")
        val lines = mutableListOf<String>()
        var currentLineChunks = mutableListOf<String>()
        for (chunk in chunks) {
            currentLineChunks.add(chunk)
            if (currentLineChunks.size == 4) {
                lines.add(currentLineChunks.joinToString("-"))
                currentLineChunks = mutableListOf()
            }
        }
        if (currentLineChunks.isNotEmpty()) {
            lines.add(currentLineChunks.joinToString("-"))
        }

        var keyY = currentY + 36f
        for (line in lines) {
            val textWidth = keyPaint.measureText(line)
            val textX = margin + (contentWidth - textWidth) / 2f
            canvas.drawText(line, textX, keyY, keyPaint)
            keyY += 28f
        }

        currentY += boxHeight + 25f

        // 5. Warning Box
        val warningHeight = 65f
        val warningBg = RectF(margin, currentY, PAGE_WIDTH - margin, currentY + warningHeight)
        val warningBgPaint = Paint().apply {
            color = Color.rgb(255, 244, 244)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val warningBorderPaint = Paint().apply {
            color = Color.rgb(255, 210, 210)
            style = Paint.Style.STROKE
            strokeWidth = 1f
            isAntiAlias = true
        }
        canvas.drawRoundRect(warningBg, 8f, 8f, warningBgPaint)
        canvas.drawRoundRect(warningBg, 8f, 8f, warningBorderPaint)

        val warningPaint = Paint().apply {
            color = Color.rgb(185, 25, 25)
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val warningText = context.getString(R.string.recovery_key_warning)
        drawWrappedText(canvas, warningText, margin + 14f, currentY + 24f, contentWidth - 28f, warningPaint, 16f)

        currentY += warningHeight + 25f

        // 6. Subtitle / Guidance
        val notePaint = Paint().apply {
            color = Color.rgb(85, 85, 85)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            isAntiAlias = true
        }
        val subtitle = context.getString(R.string.recovery_key_subtitle)
        drawWrappedText(canvas, subtitle, margin, currentY, contentWidth, notePaint, 15f)

        // 7. Footer
        val footerPaint = Paint().apply {
            color = Color.rgb(160, 160, 160)
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(
            "Secure Vault • Zero-Knowledge Architecture • Keep in a physically secure location",
            PAGE_WIDTH / 2f,
            PAGE_HEIGHT - 35f,
            footerPaint
        )
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        lineSpacing: Float
    ) {
        val words = text.split(" ")
        var line = StringBuilder()
        var y = startY
        for (word in words) {
            val testLine = if (line.isEmpty()) word else "$line $word"
            val width = paint.measureText(testLine)
            if (width > maxWidth && line.isNotEmpty()) {
                canvas.drawText(line.toString(), x, y, paint)
                y += lineSpacing
                line = StringBuilder(word)
            } else {
                line = StringBuilder(testLine)
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line.toString(), x, y, paint)
        }
    }
}

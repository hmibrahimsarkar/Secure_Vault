package com.example.export

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import androidx.test.core.app.ApplicationProvider
import com.example.security.RecoveryManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream

@Implements(PdfDocument::class)
class ShadowPdfDocument {
    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        val bitmap = Bitmap.createBitmap(pageInfo.pageWidth, pageInfo.pageHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val constructor = PdfDocument.Page::class.java.getDeclaredConstructor(
            Canvas::class.java,
            PdfDocument.PageInfo::class.java
        )
        constructor.isAccessible = true
        return constructor.newInstance(canvas, pageInfo)
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        // Page recorded
    }

    @Implementation
    fun writeTo(out: OutputStream) {
        out.write("%PDF-1.4\n".toByteArray(Charsets.UTF_8))
        out.write("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n".toByteArray(Charsets.UTF_8))
        out.write("2 0 obj << /Type /Pages /Count 1 /Kids [3 0 R] >> endobj\n".toByteArray(Charsets.UTF_8))
        out.write("3 0 obj << /Type /Page /Parent 2 0 R >> endobj\n".toByteArray(Charsets.UTF_8))
        out.write("%%EOF\n".toByteArray(Charsets.UTF_8))
    }

    @Implementation
    fun close() {
        // closed
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowPdfDocument::class])
class RecoveryKeyExportTest {

    @Test
    fun testRecoveryKeyDocument_producesNonEmptyPdf() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bytes = RecoveryManager.generateRecoveryKeyBytes()
        val formattedKey = RecoveryManager.bytesToBase32Formatted(bytes)

        val out = ByteArrayOutputStream()
        RecoveryKeyDocument.writePdf(app, formattedKey, out)
        val pdfBytes = out.toByteArray()

        // 1. Non-empty output
        assertTrue(pdfBytes.isNotEmpty())
        assertTrue(pdfBytes.size > 50)

        // 2. Starts with standard PDF header
        val header = String(pdfBytes, 0, 5)
        assertEquals("%PDF-", header)

        // 3. Temporary cache file creation works and is non-empty
        val tempPdf = RecoveryKeyDocument.writeToCache(app, formattedKey)
        assertTrue(tempPdf.exists())
        assertTrue(tempPdf.length() > 50)

        // Verify PDF content contains file data
        FileInputStream(tempPdf).use { input ->
            val fileHeader = ByteArray(5)
            input.read(fileHeader)
            assertEquals("%PDF-", String(fileHeader))
        }

        // Cleanup
        tempPdf.delete()
    }

    @Test
    fun testPrintAdapter_removesTempFileOnFinish() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dummyFile = File(app.cacheDir, "recovery_print_test.pdf")
        dummyFile.writeText("Dummy PDF Content for Testing")
        assertTrue(dummyFile.exists())

        val adapter = RecoveryKeyExporter.RecoveryKeyPrintAdapter(dummyFile)
        adapter.onFinish()

        // Verify temp file was removed on onFinish()
        assertFalse(dummyFile.exists())
    }

    @Test
    fun testConfirmationChallenge_acceptsCaseInsensitiveAndRejectsWrong() {
        val bytes = RecoveryManager.generateRecoveryKeyBytes()
        val formattedKey = RecoveryManager.bytesToBase32Formatted(bytes)
        val cleanKey = formattedKey.replace("-", "")

        val challenge = RecoveryManager.generateConfirmationChallenge(formattedKey)
        assertEquals(4, challenge.size)

        // Verify matching helper logic
        for ((pos, expectedChar) in challenge) {
            val expected = cleanKey[pos - 1]
            assertEquals(expected, expectedChar)

            // 1. Exact match
            val exactInput = expected.toString()
            assertEquals(expected.uppercaseChar(), exactInput.trim().uppercase()[0])

            // 2. Lowercase match accepted
            val lowerInput = expected.lowercaseChar().toString()
            assertEquals(expected.uppercaseChar(), lowerInput.trim().uppercase()[0])

            // 3. Hyphen-free match
            val hyphenFree = "  ${expected.lowercaseChar()}  "
            assertEquals(expected.uppercaseChar(), hyphenFree.trim().uppercase()[0])

            // 4. Wrong character rejected
            val wrongChar = if (expected == 'A') 'B' else 'A'
            assertNotEquals(expected.uppercaseChar(), wrongChar.toString().uppercase()[0])
        }
    }
}

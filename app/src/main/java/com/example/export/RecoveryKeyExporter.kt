package com.example.export

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Log
import com.example.R
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * EXPORT SECURITY EXCEPTION:
 * The security rule "never write recovery key to disk" is strictly modified for ONE action only:
 * the user-initiated PDF export or physical print.
 *
 * Rules strictly enforced:
 * 1. The PDF is written ONLY when the user explicitly triggers Print or confirms the PDF warning dialog.
 * 2. Printing creates a temporary file in cacheDir (recovery_print.pdf) which is guaranteed to be deleted
 *    in PrintDocumentAdapter.onFinish() and on screen disposal.
 * 3. PDF export saves directly to the public Downloads folder via MediaStore.Downloads.
 * 4. The recovery key is NEVER written to SharedPreferences, internal app databases, persistent files,
 *    logs, or transmitted across any network.
 * 5. Logs contain only non-sensitive event indicators: "pdf export success" or "pdf export failed".
 */
object RecoveryKeyExporter {

    private const val TAG = "RecoveryKeyExporter"

    /**
     * PrintDocumentAdapter implementation that feeds the pre-rendered single-page A4
     * PDF from cacheDir into Android's printing framework and deletes the temporary file in onFinish().
     */
    class RecoveryKeyPrintAdapter(
        private val tempPdfFile: File
    ) : PrintDocumentAdapter() {

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }

            val printDocumentInfo = PrintDocumentInfo.Builder("recovery_print.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()

            callback?.onLayoutFinished(printDocumentInfo, newAttributes != oldAttributes)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?
        ) {
            if (destination == null) {
                callback?.onWriteFailed("Null destination file descriptor")
                return
            }

            try {
                FileInputStream(tempPdfFile).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        input.copyTo(output)
                    }
                }

                if (cancellationSignal?.isCanceled == true) {
                    callback?.onWriteCancelled()
                } else {
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }
            } catch (e: Exception) {
                callback?.onWriteFailed(e.message)
            }
        }

        override fun onFinish() {
            super.onFinish()
            // Guarantee deletion of temporary cache PDF file after printing
            cleanupTempFile(tempPdfFile)
        }
    }

    /**
     * Initiates printing via the system PrintManager using a temporary file in cacheDir.
     * Safely handles devices where print services are missing or unavailable.
     */
    fun printRecoveryKey(
        activity: Activity,
        formattedKey: String,
        onError: (String) -> Unit
    ) {
        val printManager = try {
            activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        } catch (_: Exception) {
            null
        }

        if (printManager == null) {
            onError(activity.getString(R.string.print_service_unavailable))
            return
        }

        val tempPdf = try {
            RecoveryKeyDocument.writeToCache(activity, formattedKey)
        } catch (e: Exception) {
            onError(activity.getString(R.string.print_service_unavailable))
            return
        }

        try {
            val printAttributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .build()

            val jobName = "${activity.getString(R.string.app_name)} Recovery Key"
            val adapter = RecoveryKeyPrintAdapter(tempPdf)
            printManager.print(jobName, adapter, printAttributes)
        } catch (e: Exception) {
            cleanupTempFile(tempPdf)
            onError(activity.getString(R.string.print_service_unavailable))
        }
    }

    /**
     * Saves the recovery key as a single-page PDF in the public Downloads directory.
     * Uses MediaStore.Downloads (API 29+) with IS_PENDING flag for atomic writes.
     * Logs only "pdf export success" or "pdf export failed" with no sensitive key data.
     */
    fun savePdfToDownloads(
        context: Context,
        formattedKey: String
    ): Result<String> {
        val dateStamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val fileName = "vault-recovery-key-$dateStamp.pdf"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                    ?: throw IOException("Failed to create MediaStore record")

                try {
                    resolver.openOutputStream(uri)?.use { outStream ->
                        RecoveryKeyDocument.writePdf(context, formattedKey, outStream)
                    } ?: throw IOException("Failed to open output stream for $uri")

                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)

                    Log.i(TAG, "pdf export success")
                    Result.success(fileName)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    Log.e(TAG, "pdf export failed")
                    Result.failure(e)
                }
            } else {
                @Suppress("DEPRECATION")
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) {
                    downloadsDir.mkdirs()
                }
                val targetFile = File(downloadsDir, fileName)
                try {
                    FileOutputStream(targetFile).use { outStream ->
                        RecoveryKeyDocument.writePdf(context, formattedKey, outStream)
                    }
                    Log.i(TAG, "pdf export success")
                    Result.success(fileName)
                } catch (e: Exception) {
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    Log.e(TAG, "pdf export failed")
                    Result.failure(e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "pdf export failed")
            Result.failure(e)
        }
    }

    /**
     * Safely deletes any temporary cache file.
     */
    fun cleanupTempFile(file: File?) {
        try {
            if (file != null && file.exists()) {
                file.delete()
            }
        } catch (_: Exception) {}
    }
}

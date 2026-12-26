package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object AppShareHelper {

    private const val SHARED_DIR_NAME = "shared"
    private const val APK_FILE_NAME = "TapPulse.apk"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    suspend fun shareAppApk(context: Context): Result<Unit> = runCatching {
        val apkFile = withContext(Dispatchers.IO) {
            val sourceFile = File(context.applicationInfo.sourceDir)
            if (!sourceFile.exists() || !sourceFile.canRead()) {
                error("App package is unavailable to share.")
            }

            val sharedDir = File(context.cacheDir, SHARED_DIR_NAME).apply { mkdirs() }
            val destFile = File(sharedDir, APK_FILE_NAME)

            if (!destFile.exists() || destFile.length() != sourceFile.length() ||
                destFile.lastModified() < sourceFile.lastModified()
            ) {
                sourceFile.inputStream().use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            destFile
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "TapPulse.apk")
            putExtra(Intent.EXTRA_TITLE, "TapPulse.apk")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(shareIntent, "Share TapPulse APK").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }
}

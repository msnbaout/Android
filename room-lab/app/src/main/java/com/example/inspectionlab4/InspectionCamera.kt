package com.example.inspectionlab4

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * 调起系统相机拍照（ActivityResultContracts.TakePicture）。
 * 照片先写入 cacheDir/camera 下的临时文件，通过 FileProvider 生成 content:// URI 交给相机，
 * 拍完在回调里把字节复制到 filesDir/inspection-photos（见 InspectionPhotos.save）。
 */
object SystemCamera {
    private const val TMP_DIR = "camera"

    private fun tempFile(context: Context): File =
        File(File(context.cacheDir, TMP_DIR), "shot_${System.currentTimeMillis()}.jpg").apply {
            parentFile?.mkdirs()
            createNewFile()
        }

    fun newCaptureUri(context: Context): Uri {
        val file = tempFile(context)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /** 相机回调后读取结果：未保存（用户取消或文件为空）时返回 null。 */
    fun readCaptured(context: Context, uri: Uri): ByteArray? {
        val file = File(File(context.cacheDir, TMP_DIR), uri.lastPathSegment ?: return null)
        if (!file.exists() || file.length() == 0L) return null
        val bytes = file.readBytes()
        file.delete()
        return bytes
    }
}

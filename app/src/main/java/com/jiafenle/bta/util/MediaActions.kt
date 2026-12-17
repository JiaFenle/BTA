package com.jiafenle.bta.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object MediaActions {

    /** 交给系统 / 第三方播放器播放应用内可访问的文件 */
    fun openExternal(context: Context, path: String, audioOnly: Boolean): Boolean = runCatching {
        val file = File(path)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = if (audioOnly || path.endsWith(".m4a", true)) "audio/mp4" else "video/mp4"
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(view, "选择播放器").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}

package com.liomix.mikomi.core.media.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 播放器截图：只截当前**纯视频帧**（不含控件、遮罩、加载动画与手势缩放），写入相册。
 *
 * 画面本体是 TextureView，帧直接向 [PlaybackController.captureFrame] 取，
 * 不重新请求 / 解码地址：截到的就是屏幕上正在显示的那一帧，代价是分辨率跟随当前画面控件
 * （行内 / 全屏不同）。
 */
object PlayerScreenshot {

    /**
     * 抓取当前帧并保存。
     *
     * 取帧需在主线程，压缩写盘切到 IO；位图无论成败都会回收。
     *
     * @return 保存成功的文件名；当前没有可截画面或写盘失败时返回 null
     */
    suspend fun capture(context: Context, controller: PlaybackController): String? {
        val bitmap = withContext(Dispatchers.Main.immediate) { controller.captureFrame() } ?: return null
        return try {
            withContext(Dispatchers.IO) { save(context.applicationContext, bitmap) }
        } catch (_: Exception) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    /** 写入系统相册（Android 10+）；更低版本落应用外部图片目录，不额外申请存储权限 */
    private fun save(context: Context, bitmap: Bitmap): String {
        val name = "Mikomi_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToGallery(context, bitmap, name)
        } else {
            saveToAppPictures(context, bitmap, name)
        }
        return name
    }

    private fun saveToGallery(context: Context, bitmap: Bitmap, name: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Mikomi")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("insert failed")
        try {
            resolver.openOutputStream(uri)?.use { out -> writePng(bitmap, out) }
                ?: error("open stream failed")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun saveToAppPictures(context: Context, bitmap: Bitmap, name: String) {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val dir = File(base, "Mikomi").apply { mkdirs() }
        FileOutputStream(File(dir, name)).use { out -> writePng(bitmap, out) }
    }

    private fun writePng(bitmap: Bitmap, out: OutputStream) {
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "compress failed" }
    }
}

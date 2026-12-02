package com.example.jianji.core.common

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

internal class PosterGenerator(private val context: Context) {
    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun saveToGallery(content: AnnualPosterContent): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, content.fileName)
            put(MediaStore.Images.Media.MIME_TYPE, MIME_TYPE)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/简记海报")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("无法创建相册图片")
        try {
            resolver.openOutputStream(uri)?.use { writePng(content, it) }
                ?: throw IOException("无法打开相册图片")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            if (resolver.update(uri, values, null, null) != 1) throw IOException("无法发布相册图片")
            uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    suspend fun saveToDocument(content: AnnualPosterContent, uri: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        try {
            resolver.openOutputStream(uri, "wt")?.use { writePng(content, it) }
                ?: throw IOException("无法打开所选文件")
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            throw e
        }
    }

    suspend fun discardDocument(uri: Uri) = withContext(Dispatchers.IO) {
        if (!DocumentsContract.deleteDocument(context.contentResolver, uri)) {
            throw IOException("无法清理未写入的文件")
        }
    }

    suspend fun prepareShare(content: AnnualPosterContent): Intent = withContext(Dispatchers.IO) {
        val root = File(context.cacheDir, SHARE_FOLDER)
        val expiresBefore = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        root.listFiles()?.filter { it.lastModified() < expiresBefore }?.forEach { it.deleteRecursively() }
        val folder = File(root, UUID.randomUUID().toString())
        if (!folder.mkdirs()) throw IOException("无法创建分享文件夹")
        try {
            val file = File(folder, content.fileName)
            file.outputStream().use { writePng(content, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = MIME_TYPE
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, content.fileName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (e: Exception) {
            folder.deleteRecursively()
            throw e
        }
    }

    private fun writePng(content: AnnualPosterContent, stream: OutputStream) {
        val bitmap = AnnualPosterRenderer.render(content, preview = false)
        try {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw IOException("无法编码海报")
            stream.flush()
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val MIME_TYPE = "image/png"
        const val SHARE_FOLDER = "annual-poster"
    }
}

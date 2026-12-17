package com.mangacn.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.util.zip.ZipFile

val NaturalOrder = Comparator<String> { a, b ->
    val re = Regex("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)")
    val x = a.lowercase().split(re)
    val y = b.lowercase().split(re)
    var r = 0
    for (i in 0 until minOf(x.size, y.size)) {
        val p = x[i]
        val q = y[i]
        r = if (p.isNotEmpty() && q.isNotEmpty() && p.all { it.isDigit() } && q.all { it.isDigit() }) {
            val l = p.toBigInteger().compareTo(q.toBigInteger())
            l
        } else p.compareTo(q)
        if (r != 0) break
    }
    if (r != 0) r else x.size.compareTo(y.size)
}

object Importer {
    private val imgExt = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    fun displayName(ctx: Context, uri: Uri): String {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0) ?: "manga"
        }
        return uri.lastPathSegment ?: "manga"
    }

    /** 返回 null 表示成功，否则返回错误信息 */
    fun import(ctx: Context, uris: List<Uri>): String? {
        if (uris.isEmpty()) return "未选择文件"
        val name = displayName(ctx, uris.first())
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = ctx.contentResolver.getType(uris.first()) ?: ""
        val dir = File(Store.root(ctx), System.currentTimeMillis().toString()).apply { mkdirs() }
        val n = try {
            when {
                ext == "pdf" || mime == "application/pdf" -> importPdf(ctx, uris.first(), dir)
                ext == "zip" || ext == "cbz" || mime.contains("zip") -> importZip(ctx, uris.first(), dir)
                else -> importImages(ctx, uris, dir)
            }
        } catch (e: Throwable) {
            dir.deleteRecursively()
            return "导入失败：" + (e.message ?: e.javaClass.simpleName)
        }
        if (n == 0) {
            dir.deleteRecursively()
            return "没有找到可用的漫画页面"
        }
        val title = name.substringBeforeLast('.') + if (uris.size > 1) " 等" else ""
        File(dir, "title.txt").writeText(title)
        return null
    }

    private fun copyToCache(ctx: Context, uri: Uri): File {
        val f = File(ctx.cacheDir, "import_tmp")
        ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        return f
    }

    private fun importImages(ctx: Context, uris: List<Uri>, dir: File): Int {
        val sorted = uris.map { it to displayName(ctx, it) }.sortedWith { a, b -> NaturalOrder.compare(a.second, b.second) }
        var n = 0
        for ((u, nm) in sorted) {
            val e = nm.substringAfterLast('.', "jpg").lowercase().let { if (it in imgExt) it else "jpg" }
            val out = File(dir, "p_%04d.%s".format(++n, e))
            ctx.contentResolver.openInputStream(u)!!.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
        }
        return n
    }

    private fun importZip(ctx: Context, uri: Uri, dir: File): Int {
        val tmp = copyToCache(ctx, uri)
        try {
            ZipFile(tmp).use { zip ->
                val entries = zip.entries().asSequence()
                    .filter { !it.isDirectory }
                    .filter { en ->
                        val base = en.name.substringAfterLast('/')
                        !en.name.startsWith("__MACOSX") && !base.startsWith(".") &&
                            base.substringAfterLast('.', "").lowercase() in imgExt
                    }
                    .sortedWith { a, b -> NaturalOrder.compare(a.name, b.name) }
                    .toList()
                var n = 0
                for (en in entries) {
                    // 只用序号命名，避免 zip 路径穿越
                    val e = en.name.substringAfterLast('.').lowercase()
                    val out = File(dir, "p_%04d.%s".format(++n, e))
                    zip.getInputStream(en).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                }
                return n
            }
        } finally {
            tmp.delete()
        }
    }

    private fun importPdf(ctx: Context, uri: Uri, dir: File): Int {
        val tmp = copyToCache(ctx, uri)
        val pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            PdfRenderer(pfd).use { r ->
                for (i in 0 until r.pageCount) {
                    r.openPage(i).use { page ->
                        val w = 1600
                        val h = (page.height.toFloat() * w / page.width).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(dir, "p_%04d.jpg".format(i + 1)).outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.JPEG, 90, it)
                        }
                        bmp.recycle()
                    }
                }
                return r.pageCount
            }
        } finally {
            pfd.close()
            tmp.delete()
        }
    }
}

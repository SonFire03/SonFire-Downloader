package fr.sonfire.downloader.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.AtomicFile
import fr.sonfire.downloader.domain.WallpaperPolicy
import java.io.File

/** Normalized private copy. Never keeps the gallery URI or original EXIF data. */
class WallpaperStore(private val context: Context) {
    private val directory = File(context.filesDir, "appearance")
    private val image get() = AtomicFile(File(directory, "wallpaper.jpg"))
    private val data = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    fun veil() = WallpaperPolicy.veil(runCatching { data.getInt("wallpaper_veil", WallpaperPolicy.DEFAULT_VEIL) }.getOrDefault(WallpaperPolicy.DEFAULT_VEIL))
    fun setVeil(value: Int) { data.edit().putInt("wallpaper_veil", WallpaperPolicy.veil(value)).apply() }
    @Synchronized fun load(): Bitmap? = runCatching { image.openRead().use { BitmapFactory.decodeStream(it) } }.getOrNull()
    @Synchronized fun remove() {
        image.delete()
        check(!image.baseFile.exists() && !File(directory, "wallpaper.jpg.bak").exists())
    }
    @Synchronized fun importImage(uri: Uri): Bitmap {
        require(uri.scheme == "content")
        val raw = File.createTempFile("wallpaper-import-", ".image", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input -> raw.outputStream().use { WallpaperPolicy.copyBounded(input, it) } }
                ?: error("WALLPAPER_INVALID")
            val bitmap = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(raw)) { decoder, info, _ ->
                val (width, height) = WallpaperPolicy.dimensions(info.size.width, info.size.height)
                if (width != info.size.width || height != info.size.height) decoder.setTargetSize(width, height)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            } else decodeLegacy(raw)
            directory.mkdirs()
            var output: java.io.FileOutputStream? = null
            try {
                output = image.startWrite()
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
                image.finishWrite(output)
            } catch (failure: Exception) { image.failWrite(output); bitmap.recycle(); throw failure }
            return bitmap
        } finally { raw.delete() }
    }
    private fun decodeLegacy(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        WallpaperPolicy.dimensions(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while ((maxOf(bounds.outWidth, bounds.outHeight) + sample - 1) / sample > WallpaperPolicy.MAX_EDGE) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("WALLPAPER_INVALID")
        val orientation = runCatching { ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        val matrix = Matrix().apply {
            when (orientation) {
                2 -> postScale(-1f, 1f); 3 -> postRotate(180f); 4 -> postScale(1f, -1f)
                5 -> { postRotate(90f); postScale(-1f, 1f) }; 6 -> postRotate(90f)
                7 -> { postRotate(270f); postScale(-1f, 1f) }; 8 -> postRotate(270f)
            }
        }
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { if (it !== bitmap) bitmap.recycle() }
    }
}

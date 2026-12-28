package com.velvet.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * On-device copies of pictures the user picked: the profile photo and playlist covers.
 * A picked gallery image is copied once into private app storage (so no lasting
 * permission on the gallery item is needed), checked to be a real image, size-capped,
 * and written atomically (temp file + rename) so a failed copy never replaces a
 * working picture.
 */
class LocalImageStore(private val context: Context) {

    private val profileDir: File
        get() = File(context.filesDir, "profile").apply { mkdirs() }

    private val playlistDir: File
        get() = File(context.filesDir, "playlist_covers").apply { mkdirs() }

    fun profilePhotoFile(): File = File(profileDir, "avatar.img")

    fun playlistCoverFile(playlistId: Long): File = File(playlistDir, "cover_$playlistId.img")

    /** Saved profile photo path, or null when none exists. */
    fun profilePhotoPath(): String? =
        profilePhotoFile().takeIf { it.isFile && it.length() > 0L }?.absolutePath

    suspend fun saveProfilePhoto(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        copyImage(uri, profilePhotoFile())
    }

    suspend fun savePlaylistCover(playlistId: Long, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        copyImage(uri, playlistCoverFile(playlistId))
    }

    fun deleteProfilePhoto() {
        runCatching { profilePhotoFile().delete() }
    }

    fun deletePlaylistCover(playlistId: Long) {
        runCatching { playlistCoverFile(playlistId).delete() }
    }

    private fun copyImage(uri: Uri, target: File): Boolean {
        val tmp = File(target.parentFile, target.name + ".tmp")
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return false
            input.use { source ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_IMAGE_BYTES) return false
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }
            if (tmp.length() == 0L) return false
            // Must decode as an image: rejects PDFs, text files and other picker mistakes.
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.absolutePath, options)
            if (options.outWidth <= 0 || options.outHeight <= 0) return false
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            target.isFile && target.length() > 0L
        } catch (e: Exception) {
            false
        } finally {
            runCatching { if (tmp.exists()) tmp.delete() }
        }
    }

    private companion object {
        const val MAX_IMAGE_BYTES = 25L * 1024 * 1024
    }
}

/** [this] path when it points to a file that still exists on disk, else null. */
fun String?.existingLocalImage(): String? =
    this?.takeIf { it.isNotBlank() && File(it).isFile && File(it).length() > 0L }

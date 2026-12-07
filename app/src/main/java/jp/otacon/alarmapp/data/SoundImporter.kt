package jp.otacon.alarmapp.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ファイルピッカーで選ばれた音声ファイルをアプリ内部ストレージへコピーする。
 * content:// URI の読み取り権限は失効し得るため、必ずコピーを基本とし、
 * 鳴動時に URI が読めなくなる問題を避ける。
 */
object SoundImporter {

    suspend fun importFromUri(context: Context, uri: Uri): ImportedSound? =
        withContext(Dispatchers.IO) {
            val displayName = queryDisplayName(context, uri) ?: "imported.mp3"
            val id = System.currentTimeMillis()
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val fileName = "sound_${id}_$safeName"
            val dest = AlarmRepository.soundFile(context, fileName)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: return@withContext null
                ImportedSound(id = id, displayName = displayName, fileName = fileName)
            } catch (e: Exception) {
                dest.delete()
                null
            }
        }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }
}

package app.caloriecount.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.IOException

class SafBackupFolder(private val context: Context, treeUri: Uri) : BackupFolder {
    private val dir: DocumentFile = DocumentFile.fromTreeUri(context, treeUri)
        ?: throw IOException("Backup folder unavailable")

    override fun listFileNames(): List<String> = dir.listFiles().mapNotNull { it.name }

    override fun write(name: String, bytes: ByteArray) {
        if (!dir.canWrite()) throw IOException("Backup folder is not writable")
        dir.findFile(name)?.delete()
        val file = dir.createFile("application/json", name) ?: throw IOException("Could not create $name")
        val out = context.contentResolver.openOutputStream(file.uri, "wt") ?: throw IOException("Could not open $name")
        out.use { it.write(bytes) }
    }

    override fun delete(name: String) {
        dir.findFile(name)?.delete()
    }
}

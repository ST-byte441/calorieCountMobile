package app.caloriecount.backup

interface BackupFolder {
    fun listFileNames(): List<String>
    fun write(name: String, bytes: ByteArray)
    fun delete(name: String)
}

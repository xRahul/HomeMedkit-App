package `in`.rahulja.medicinekit.utils

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.rahulja.medicinekit.R
import `in`.rahulja.medicinekit.data.MedicineDatabase
import `in`.rahulja.medicinekit.receivers.AlarmSetter
import `in`.rahulja.medicinekit.utils.AppPreferences
import org.koin.compose.koinInject
import `in`.rahulja.medicinekit.utils.extensions.restartApplication
import `in`.rahulja.medicinekit.utils.extensions.showToast
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

fun interface ActionHandler {
    fun handle(actionResult: ActionResult)
}

sealed interface ContractResult {
    data object Error : ContractResult
    data class Success(val uri: Uri) : ContractResult
}

data class ActionResult(
    val onAction: suspend () -> Boolean?,
    val onResult: (Boolean?) -> Unit
)

class ActionExport(
    private val launcher: ManagedActivityResultLauncher<String, *>,
    private val fileName: String
) {
    fun launch() = launcher.launch(fileName)
}

class ActionImport<I>(
    private val launcher: ManagedActivityResultLauncher<I, *>,
    private val mimeType: I
) {
    fun launch() = launcher.launch(mimeType)
}

internal fun isSupportedRestoreVersion(version: Int): Boolean = version >= 38

object DataManager {
    private val ALLOWED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")

    private fun isSafeImageEntry(entry: ZipEntry, baseDir: File): Boolean {
        val name = entry.name
        if (name.isBlank()) return false
        if (name.contains("..") || name.startsWith("/") || name.contains("//")) return false
        val ext = name.substringAfterLast(".", "").lowercase()
        if (ext !in ALLOWED_IMAGE_EXTENSIONS) return false
        val target = File(baseDir, name)
        return try {
            target.canonicalPath.startsWith(baseDir.canonicalPath)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun exportImages(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val mimeTypeMap = MimeTypeMap.getSingleton()
        val images = context.filesDir.listFiles { file ->
            val mimeType = mimeTypeMap.getMimeTypeFromExtension(file.extension)

            mimeType != null && mimeType.startsWith(MimeType.IMAGES)
        }

        if (images.isNullOrEmpty()) {
            false
        } else {
            try {
                val outputStream = context.contentResolver.openOutputStream(uri) ?: return@withContext false
                ZipOutputStream(outputStream).use { zipOutputStream ->
                    images.forEach { file ->
                        file.inputStream().use { inputStream ->
                            val zipEntry = ZipEntry(file.name)
                            zipOutputStream.putNextEntry(zipEntry)
                            inputStream.copyTo(zipOutputStream)
                            zipOutputStream.closeEntry()
                        }
                    }
                }

                true
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun importImages(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.let { inputStream ->
                ZipInputStream(inputStream).use { zipInputStream ->
                    var entry: ZipEntry? = zipInputStream.nextEntry

                    while (entry != null) {
                        if (isSafeImageEntry(entry, context.filesDir)) {
                            File(context.filesDir, entry.name).outputStream().use { outputStream ->
                                zipInputStream.copyTo(outputStream)
                            }
                        }

                        zipInputStream.closeEntry()
                        entry = zipInputStream.nextEntry
                    }
                }
            }

            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun exportDatabase(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val database = MedicineDatabase.getInstance(context)
        val path = context.getDatabasePath(database.openHelper.databaseName)

        try {
            try {
                database.openHelper.writableDatabase.execSQL("PRAGMA wal_checkpoint(FULL)")
            } catch (_: Exception) {
            }
            MedicineDatabase.close()

            val outputStream = context.contentResolver.openOutputStream(uri) ?: return@withContext false
            outputStream.use { out ->
                path.inputStream().use { inputStream ->
                    inputStream.copyTo(out)
                }
            }

            true
        } catch (_: Exception) {
            false
        } finally {
            try {
                MedicineDatabase.getInstance(context)
            } catch (_: Exception) {
            }
        }
    }

    suspend fun exportAll(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val database = MedicineDatabase.getInstance(context)
        val dbPath = context.getDatabasePath(database.openHelper.databaseName)
        val mimeTypeMap = MimeTypeMap.getSingleton()
        val images = context.filesDir.listFiles { file ->
            val mimeType = mimeTypeMap.getMimeTypeFromExtension(file.extension)
            mimeType != null && mimeType.startsWith(MimeType.IMAGES)
        }

        try {
            MedicineDatabase.close()

            context.contentResolver.openOutputStream(uri)?.let { outputStream ->
                ZipOutputStream(outputStream).use { zipOutputStream ->
                    // Export Database
                    dbPath.inputStream().use { inputStream ->
                        zipOutputStream.putNextEntry(ZipEntry(DATABASE_NAME))
                        inputStream.copyTo(zipOutputStream)
                        zipOutputStream.closeEntry()
                    }

                    // Export Images
                    images?.forEach { file ->
                        file.inputStream().use { inputStream ->
                            zipOutputStream.putNextEntry(ZipEntry("images/${file.name}"))
                            inputStream.copyTo(zipOutputStream)
                            zipOutputStream.closeEntry()
                        }
                    }
                }
                true
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun readIdentityHash(path: String): String? = try {
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            if (!database.isDatabaseIntegrityOk) {
                null
            } else {
                database.rawQuery("SELECT identity_hash FROM room_master_table LIMIT 1", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun readUserVersion(path: String): Int = try {
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            database.rawQuery("PRAGMA user_version", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        }
    } catch (_: Exception) {
        0
    }

    private suspend fun swapDatabaseFile(context: Context, incoming: File): Boolean {
        if (readIdentityHash(incoming.path) == null) return false
        if (!isSupportedRestoreVersion(readUserVersion(incoming.path))) return false

        val database = MedicineDatabase.getInstance(context)
        val target = context.getDatabasePath(database.openHelper.databaseName)
        AlarmSetter.getInstance(context).cancelAll()
        try {
            database.openHelper.writableDatabase.execSQL("PRAGMA wal_checkpoint(FULL)")
        } catch (_: Exception) {
        }
        MedicineDatabase.close()

        val dir = target.parentFile ?: context.filesDir
        val backup = File(dir, target.name + ".pre_restore_backup")
        val staged = File(dir, target.name + ".restore_tmp")
        return try {
            if (target.exists()) target.copyTo(backup, overwrite = true)
            incoming.copyTo(staged, overwrite = true)
            listOf("-wal", "-shm", "-journal").forEach { File(target.path + it).delete() }
            if (!staged.renameTo(target)) {
                staged.copyTo(target, overwrite = true)
                staged.delete()
            }
            MedicineDatabase.getInstance(context).appDAO().getAllMedicines()
            backup.delete()
            true
        } catch (_: Exception) {
            try {
                if (backup.exists()) {
                    listOf("-wal", "-shm", "-journal").forEach { File(target.path + it).delete() }
                    backup.copyTo(target, overwrite = true)
                    backup.delete()
                }
                MedicineDatabase.getInstance(context)
            } catch (_: Exception) {
            }
            false
        } finally {
            staged.delete()
        }
    }

    suspend fun importAll(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val stagingDir = File(context.cacheDir, "import_all_staging")
            stagingDir.deleteRecursively()
            stagingDir.mkdirs()
            val incomingDb = File(stagingDir, DATABASE_NAME)
            var seenDb = false

            val opened = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                ZipInputStream(inputStream).use { zipInputStream ->
                    var entry: ZipEntry? = zipInputStream.nextEntry
                    while (entry != null) {
                        when {
                            entry.name == DATABASE_NAME -> {
                                incomingDb.outputStream().use { outputStream ->
                                    zipInputStream.copyTo(outputStream)
                                }
                                seenDb = true
                            }
                            entry.name.startsWith("images/") && isSafeImageEntry(entry, stagingDir) -> {
                                val fileName = entry.name.removePrefix("images/").substringAfterLast("/")
                                if (fileName.isNotBlank()) {
                                    File(stagingDir, fileName).outputStream().use { outputStream ->
                                        zipInputStream.copyTo(outputStream)
                                    }
                                }
                            }
                        }
                        zipInputStream.closeEntry()
                        entry = zipInputStream.nextEntry
                    }
                }
                true
            } ?: false

            val ok = opened && seenDb && swapDatabaseFile(context, incomingDb)

            if (ok) {
                stagingDir.listFiles()
                    ?.filter { it.name != DATABASE_NAME }
                    ?.forEach { staged ->
                        try {
                            staged.copyTo(File(context.filesDir, staged.name), overwrite = true)
                        } catch (_: Exception) {
                        }
                    }
            }
            stagingDir.deleteRecursively()
            ok
        } catch (_: Exception) {
            false
        }
    }

    suspend fun importDatabase(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "database_temp.sqlite")
        try {
            val copied = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                tempFile.outputStream().use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
                true
            } ?: false
            copied && swapDatabaseFile(context, tempFile)
        } catch (_: Exception) {
            false
        } finally {
            tempFile.delete()
        }
    }

    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        val mimeTypeMap = MimeTypeMap.getSingleton()
        val images = MedicineDatabase.getInstance(context).appDAO().getAllImageNames().toSet()

        coroutineScope {
            launch { context.cacheDir?.deleteRecursively() }
            launch {
                context.filesDir?.listFiles { file ->
                    val mimeType = mimeTypeMap.getMimeTypeFromExtension(file.extension)

                    mimeType != null && mimeType.startsWith(MimeType.IMAGES) && file.name !in images
                }?.forEach(File::delete)
            }
        }

        true
    }
}

@Composable
fun launcherExportAll(actionHandler: ActionHandler): ActionExport {
    val context = LocalContext.current
    val preferences: AppPreferences = koinInject()
    val launcher = rememberContractLauncher(
        contract = CreateDocument(MimeType.ZIP),
        onResult = rememberDataAction(actionHandler) { uri ->
            DataManager.exportAll(context, uri).also { isSuccess ->
                if (isSuccess) {
                    preferences.addImportedKey()
                    context.restartApplication()
                }
            }
        }
    )

    return remember(launcher) {
        ActionExport(
            launcher = launcher,
            fileName = "backup_all.zip"
        )
    }
}

@Composable
fun launcherImportAll(actionHandler: ActionHandler): ActionImport<String> {
    val context = LocalContext.current
    val preferences: AppPreferences = koinInject()
    val launcher = rememberContractLauncher(
        contract = ActivityResultContracts.GetContent(),
        onResult = rememberDataAction(actionHandler) { uri ->
            DataManager.importAll(context, uri).also { isSuccess ->
                if (isSuccess) {
                    preferences.addImportedKey()
                    context.restartApplication()
                }
            }
        }
    )

    return remember(launcher) {
        ActionImport(
            launcher = launcher,
            mimeType = MimeType.ZIP
        )
    }
}

@Composable
fun launcherExportImages(actionHandler: ActionHandler): ActionExport {
    val context = LocalContext.current
    val launcher = rememberContractLauncher(
        contract = CreateDocument(MimeType.ZIP),
        onResult = rememberDataAction(actionHandler) { uri ->
            DataManager.exportImages(context, uri)
        }
    )

    return remember(launcher) {
        ActionExport(
            launcher = launcher,
            fileName = "images.zip"
        )
    }
}

@Composable
fun launcherImportImages(actionHandler: ActionHandler): ActionImport<String> {
    val context = LocalContext.current
    val launcher = rememberContractLauncher(
        contract = ActivityResultContracts.GetContent(),
        onResult = rememberDataAction(actionHandler) { uri ->
            DataManager.importImages(context, uri)
        }
    )

    return remember(launcher) {
        ActionImport(
            launcher = launcher,
            mimeType = MimeType.ZIP
        )
    }
}

@Composable
fun launcherExportDatabase(actionHandler: ActionHandler): ActionExport {
    val context = LocalContext.current
    val preferences: AppPreferences = koinInject()
    val launcher = rememberContractLauncher(
        contract = CreateDocument(MimeType.Database.DB_SQLITE_VND),
        onResult = rememberDataAction(actionHandler) { uri ->
            DataManager.exportDatabase(context, uri).also { isSuccess ->
                if (isSuccess) {
                    preferences.addImportedKey()
                    context.restartApplication()
                }
            }
        }
    )

    return remember(launcher) {
        ActionExport(
            launcher = launcher,
            fileName = "exported.sqlite3"
        )
    }
}

@Composable
fun launcherImportDatabase(actionHandler: ActionHandler): ActionImport<Array<String>> {
    val context = LocalContext.current
    val preferences: AppPreferences = koinInject()
    val launcher = rememberContractLauncher(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = rememberDataAction(actionHandler) { uri ->
            DataManager.importDatabase(context, uri).also { isSuccess ->
                if (isSuccess) {
                    preferences.addImportedKey()
                    context.restartApplication()
                }
            }
        }
    )

    return remember(launcher) {
        ActionImport(
            launcher = launcher,
            mimeType = MimeType.Database.array
        )
    }
}

@Composable
private fun <I, O> rememberContractLauncher(
    contract: ActivityResultContract<I, O>,
    onResult: (ContractResult) -> Unit
) = rememberLauncherForActivityResult(contract) { result ->
    val isSuccess = when (result) {
        is Uri? -> result != null
        is Boolean -> result
        else -> false
    }

    if (isSuccess && result is Uri) {
        onResult(ContractResult.Success(result))
    } else {
        onResult(ContractResult.Error)
    }
}

@Composable
private fun rememberDataAction(
    actionHandler: ActionHandler,
    action: suspend (Uri) -> Boolean?
): (ContractResult) -> Unit {
    val context = LocalContext.current

    return { result ->
        when (result) {
            ContractResult.Error -> context.showToast(R.string.text_error)
            is ContractResult.Success -> {
                actionHandler.handle(
                    actionResult = ActionResult(
                        onAction = { action(result.uri) },
                        onResult = { isSuccess ->
                            context.showToast(
                                message = if (isSuccess == true) R.string.text_success
                                else R.string.text_error
                            )
                        }
                    )
                )
            }
        }
    }
}

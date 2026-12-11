package `in`.rahulja.medicinekit.data.repository

import androidx.room.withTransaction
import `in`.rahulja.medicinekit.data.MedicineDatabase
import `in`.rahulja.medicinekit.data.dao.AppDAO
import `in`.rahulja.medicinekit.data.dto.Image
import `in`.rahulja.medicinekit.data.dto.Medicine
import `in`.rahulja.medicinekit.data.dto.MedicineKit
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MedicineRepository(
    private val database: MedicineDatabase,
) {
    private val dao get() = database.appDAO()
    fun getKitsFlow() = dao.getKitsFlow()

    suspend fun saveMedicine(medicine: Medicine, kits: List<Long>, images: List<String>): Long =
        database.withTransaction {
            val id = dao.insertMedicine(medicine)
            dao.pinKit(kits.map { MedicineKit(id, it) })
            dao.updateImages(images.mapIndexed { index, image -> Image(medicineId = id, position = index, image = image) })
            id
        }

    suspend fun updateMedicine(medicine: Medicine, kits: List<Long>, images: List<String>) {
        database.withTransaction {
            dao.deleteMedicineKitsByMedicineId(medicine.id)
            dao.pinKit(kits.map { MedicineKit(medicine.id, it) })
            dao.updateImages(images.mapIndexed { index, image -> Image(medicineId = medicine.id, position = index, image = image) })
            dao.updateMedicine(medicine)
        }
    }

    suspend fun deleteMedicine(medicine: Medicine, images: List<String>, directory: File) = withContext(Dispatchers.IO) {
        dao.deleteMedicine(medicine)
        images.forEach { image ->
            if (dao.getImageCount(image) == 0) {
                val file = File(directory, image)
                val dirPath = directory.canonicalPath
                if (file.canonicalPath.startsWith(dirPath + File.separator)) {
                    file.delete()
                }
            }
        }
    }
}

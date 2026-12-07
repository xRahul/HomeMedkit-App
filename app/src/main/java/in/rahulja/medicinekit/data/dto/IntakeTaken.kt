package `in`.rahulja.medicinekit.data.dto

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import `in`.rahulja.medicinekit.utils.BLANK
import `in`.rahulja.medicinekit.utils.enums.DoseType

@Serializable
@Entity(
    tableName = "intakes_taken",
    indices = [
        Index(value = ["medicineId"]),
        Index(value = ["intakeId"]),
        Index(value = ["alarmId"])
    ]
)
data class IntakeTaken(
    @PrimaryKey(autoGenerate = true)
    val takenId: Long = 0L,
    val medicineId: Long = 0L,
    val intakeId: Long = 0L,
    val alarmId: Long = 0L,
    val productName: String = BLANK,
    val formName: String = BLANK,
    val amount: Double = 0.0,
    val doseType: DoseType = DoseType.UNKNOWN,
    val image: String = BLANK,
    val trigger: Long = 0L,
    val inFact: Long = 0L,
    val taken: Boolean = false,
    val notified: Boolean = false
)
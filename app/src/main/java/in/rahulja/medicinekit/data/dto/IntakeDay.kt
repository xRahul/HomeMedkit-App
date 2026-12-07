package `in`.rahulja.medicinekit.data.dto

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.ForeignKey.Companion.CASCADE
import androidx.room.Index
import java.time.DayOfWeek
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "intake_days",
    primaryKeys = ["intakeId", "day"],
    foreignKeys = [
        ForeignKey(
            entity = Intake::class,
            parentColumns = ["intakeId"],
            childColumns = ["intakeId"],
            onUpdate = CASCADE,
            onDelete = CASCADE
        )
    ],
    indices = [Index(value = ["intakeId"])]
)
data class IntakeDay(
    val intakeId: Long,
    val day: DayOfWeek
)

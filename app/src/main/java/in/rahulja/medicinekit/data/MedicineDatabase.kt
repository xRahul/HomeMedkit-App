package `in`.rahulja.medicinekit.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import `in`.rahulja.medicinekit.data.dao.AppDAO
import `in`.rahulja.medicinekit.data.dto.Alarm
import `in`.rahulja.medicinekit.data.dto.Converters
import `in`.rahulja.medicinekit.data.dto.Image
import `in`.rahulja.medicinekit.data.dto.Intake
import `in`.rahulja.medicinekit.data.dto.IntakeDay
import `in`.rahulja.medicinekit.data.dto.IntakeTaken
import `in`.rahulja.medicinekit.data.dto.IntakeTime
import `in`.rahulja.medicinekit.data.dto.Kit
import `in`.rahulja.medicinekit.data.dto.Medicine
import `in`.rahulja.medicinekit.data.dto.MedicineFTS
import `in`.rahulja.medicinekit.data.dto.MedicineKit
import `in`.rahulja.medicinekit.utils.DATABASE_NAME
import kotlinx.coroutines.Dispatchers

@Database(
    entities = [
        Medicine::class,
        Intake::class,
        Alarm::class,
        IntakeDay::class,
        Kit::class,
        MedicineKit::class,
        IntakeTime::class,
        IntakeTaken::class,
        Image::class,
        MedicineFTS::class,
    ],
    version = 40,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MedicineDatabase : RoomDatabase() {

    abstract fun appDAO(): AppDAO

    companion object {
        @Volatile
        private var INSTANCE: MedicineDatabase? = null

        fun getInstance(context: Context): MedicineDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }

        private val MIGRATION_38_39 = object : Migration(38, 39) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Index names must match Room-generated schema (39.json): index_* prefix.
                database.execSQL("CREATE INDEX IF NOT EXISTS index_intake_days_intakeId ON intake_days(intakeId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_intakes_taken_medicineId ON intakes_taken(medicineId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_intakes_taken_intakeId ON intakes_taken(intakeId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_intakes_taken_alarmId ON intakes_taken(alarmId)")
            }
        }

        // Defensive: v39 shipped with idx_* names in the broken 38->39 migration.
        // Drop any idx_* leftovers and ensure index_* exist.
        private val MIGRATION_39_40 = object : Migration(39, 40) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("DROP INDEX IF EXISTS idx_intake_days_intakeId")
                database.execSQL("DROP INDEX IF EXISTS idx_intakes_taken_medicineId")
                database.execSQL("DROP INDEX IF EXISTS idx_intakes_taken_intakeId")
                database.execSQL("DROP INDEX IF EXISTS idx_intakes_taken_alarmId")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_intake_days_intakeId ON intake_days(intakeId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_intakes_taken_medicineId ON intakes_taken(medicineId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_intakes_taken_intakeId ON intakes_taken(intakeId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_intakes_taken_alarmId ON intakes_taken(alarmId)")
            }
        }

        private fun buildDatabase(context: Context) =
            Room.databaseBuilder(
                context = context.applicationContext,
                klass = MedicineDatabase::class.java,
                name = DATABASE_NAME,
            )
                .addMigrations(MIGRATION_38_39, MIGRATION_39_40)
                // Destructive fallback ONLY for pre-38 databases (no real migrations exist below 38).
                // Databases on 38+ must follow the real migration path above, never wipe.
                .fallbackToDestructiveMigrationFrom(*Array(37) { it + 1 }.toIntArray())
                .fallbackToDestructiveMigrationOnDowngrade()
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()

        fun close() {
            INSTANCE?.close()
            INSTANCE = null
        }
    }
}

package `in`.rahulja.medicinekit.receivers

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.AlarmManager.RTC_WAKEUP
import android.app.PendingIntent.FLAG_CANCEL_CURRENT
import android.app.PendingIntent.FLAG_IMMUTABLE
import android.app.PendingIntent.FLAG_UPDATE_CURRENT
import android.app.PendingIntent.getBroadcast
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import `in`.rahulja.medicinekit.data.MedicineDatabase
import `in`.rahulja.medicinekit.data.dto.Alarm
import `in`.rahulja.medicinekit.utils.ALARM_ID
import `in`.rahulja.medicinekit.utils.Formatter
import `in`.rahulja.medicinekit.utils.AppPreferences
import `in`.rahulja.medicinekit.utils.extensions.canScheduleExactAlarms
import java.time.LocalTime
import java.time.ZonedDateTime

class AlarmSetter private constructor(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val database get() = MedicineDatabase.getInstance(context)

    private val alarmIntent = Intent(context, AlarmReceiver::class.java)
    private val preAlarmIntent = Intent(context, PreAlarmReceiver::class.java)

    private fun schedule(trigger: Long, pending: PendingIntent) {
        with(manager) {
            if (context.canScheduleExactAlarms()) {
                if (AppPreferences.getInstance(context).useAlarmClock) {
                    setAlarmClock(AlarmManager.AlarmClockInfo(trigger, pending), pending)
                } else {
                    setExactAndAllowWhileIdle(RTC_WAKEUP, trigger, pending)
                }
            } else {
                setAndAllowWhileIdle(RTC_WAKEUP, trigger, pending)
            }
        }
    }

    fun setAlarm(takenId: Long, trigger: Long) {
        val pending = getBroadcast(
            context,
            takenId.toInt(),
            alarmIntent.putExtra(ALARM_ID, takenId),
            FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE
        )

        schedule(trigger, pending)
    }

    suspend fun setPreAlarm(intakeId: Long) {
        val alarm = database.appDAO().getNextFutureAlarmByIntakeId(intakeId, System.currentTimeMillis()) ?: return
        val preTrigger = alarm.trigger - 1800000L

        val pending = getBroadcast(
            context,
            alarm.alarmId.toInt(),
            preAlarmIntent.putExtra(ALARM_ID, alarm.alarmId),
            FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE
        )

        schedule(preTrigger, pending)
    }

    suspend fun removeAlarm(intakeId: Long) {
        val nextAlarm = database.appDAO().getNextAlarmByIntakeId(intakeId) ?: return

        val pendingA = getBroadcast(
            context,
            nextAlarm.alarmId.toInt(),
            preAlarmIntent.putExtra(ALARM_ID, nextAlarm.alarmId),
            FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE
        )

        val pendingB = getBroadcast(
            context,
            nextAlarm.alarmId.toInt(),
            alarmIntent.putExtra(ALARM_ID, nextAlarm.alarmId),
            FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE
        )

        with(manager) {
            cancel(pendingA)
            cancel(pendingB)
        }

        database.appDAO().getPendingTakenByIntakeId(intakeId, System.currentTimeMillis()).forEach { taken ->
            val pendingTaken = getBroadcast(
                context,
                taken.takenId.toInt(),
                alarmIntent.putExtra(ALARM_ID, taken.takenId),
                FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE
            )
            manager.cancel(pendingTaken)
        }
    }

    suspend fun resetAll() {
        val dao = database.appDAO()
        val now = System.currentTimeMillis()
        dao.getAllIntakes().map { it.intakeId }.distinct().forEach { setPreAlarm(it) }
        dao.getPendingTaken(now).forEach { setAlarm(it.takenId, it.trigger) }
    }

    suspend fun cancelAll() {
        database.appDAO().getAllAlarms().forEach {
            with(manager) {
                cancel(
                    getBroadcast(
                        context,
                        it.alarmId.toInt(),
                        preAlarmIntent.putExtra(ALARM_ID, it.alarmId),
                        FLAG_CANCEL_CURRENT or FLAG_IMMUTABLE
                    )
                )

                cancel(
                    getBroadcast(
                        context,
                        it.alarmId.toInt(),
                        alarmIntent.putExtra(ALARM_ID, it.alarmId),
                        FLAG_CANCEL_CURRENT or FLAG_IMMUTABLE
                    )
                )
            }
        }
        database.appDAO().getPendingTaken(0L).forEach { taken ->
            manager.cancel(
                getBroadcast(
                    context,
                    taken.takenId.toInt(),
                    alarmIntent.putExtra(ALARM_ID, taken.takenId),
                    FLAG_CANCEL_CURRENT or FLAG_IMMUTABLE
                )
            )
        }
    }

    fun checkExpiration(check: Boolean) {
        val broadcast = getBroadcast(
            context,
            81000,
            Intent(context, ExpirationReceiver::class.java),
            FLAG_IMMUTABLE or FLAG_UPDATE_CURRENT
        )

        with(manager) {
            if (check) {
                val now = ZonedDateTime.now(Formatter.ZONE)
                val noonToday = ZonedDateTime.of(now.toLocalDate(), LocalTime.NOON, Formatter.ZONE)
                val nextNoon = if (now.isBefore(noonToday)) noonToday else noonToday.plusDays(1)
                val nextTime = nextNoon.toInstant().toEpochMilli()

                schedule(nextTime, broadcast)
            } else {
                cancel(broadcast)
            }
        }
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var INSTANCE: AlarmSetter? = null

        fun getInstance(context: Context) = INSTANCE ?: synchronized(this) {
            AlarmSetter(context.applicationContext).also { INSTANCE = it }
        }
    }
}

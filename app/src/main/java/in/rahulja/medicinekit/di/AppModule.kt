package `in`.rahulja.medicinekit.di

import androidx.work.WorkManager
import `in`.rahulja.medicinekit.receivers.AlarmSetter
import `in`.rahulja.medicinekit.utils.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val appModule = module {
    single { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    single { AppPreferences.getInstance(androidContext(), get()) }
    single { AlarmSetter.getInstance(androidContext()) }
    single { WorkManager.getInstance(androidContext()) }
}

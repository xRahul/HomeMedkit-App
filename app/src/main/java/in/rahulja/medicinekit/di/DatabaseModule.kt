package `in`.rahulja.medicinekit.di

import `in`.rahulja.medicinekit.data.MedicineDatabase
import `in`.rahulja.medicinekit.data.repository.MedicineRepository
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

val databaseModule = module {
    // Factories, not singles: MedicineDatabase.getInstance returns the CURRENT
    // instance (after close()+restore a new one replaces the closed one).
    factory { MedicineDatabase.getInstance(androidContext()) }

    factory { get<MedicineDatabase>().appDAO() }

    factoryOf(::MedicineRepository)
}

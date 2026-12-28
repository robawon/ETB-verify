package com.example.di

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.PaymentCheckStore
import com.example.data.local.PolicyProgressStore
import com.example.data.repository.ScanRepository
import com.example.domain.classifier.BanknoteClassifier
import com.example.presentation.localization.LocalizationManager
import com.example.ui.theme.ThemeManager

/**
 * Manual dependency container providing app-wide repositories, stores, and long-lived helpers.
 * Keeps construction logic out of Activities and Composables while remaining simple and testable.
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(appContext)
    }

    val scanRepository: ScanRepository by lazy {
        ScanRepository(database.scanDao(), database.incidentDao())
    }

    val policyProgressStore: PolicyProgressStore by lazy {
        PolicyProgressStore(appContext)
    }

    val paymentCheckStore: PaymentCheckStore by lazy {
        PaymentCheckStore(appContext)
    }

    val localizationManager: LocalizationManager by lazy {
        LocalizationManager()
    }

    val themeManager: ThemeManager by lazy {
        ThemeManager(appContext)
    }

    val classifier: BanknoteClassifier by lazy {
        BanknoteClassifier(appContext)
    }

    /**
     * Releases native resources owned by the container when the host Activity is destroyed.
     */
    fun close() {
        classifier.close()
    }
}

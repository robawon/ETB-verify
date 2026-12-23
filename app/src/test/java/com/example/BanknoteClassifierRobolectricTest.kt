package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.domain.classifier.BanknoteClassifier
import com.example.domain.classifier.ModelLoadState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BanknoteClassifierRobolectricTest {

    @Test
    fun missingAssetReportsMissingStateAndHonestUncertainVerdict() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val classifier = BanknoteClassifier(context)
        try {
            val diag = withTimeout(5_000) {
                classifier.modelDiagnostics.first { it.state != ModelLoadState.LOADING }
            }
            assertEquals(ModelLoadState.MISSING, diag.state)
            assertFalse(classifier.isModelLoaded())

            val testBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            val result = classifier.classifyBanknote(testBitmap, targetDenomination = 200)
            testBitmap.recycle()

            assertTrue(result.isUncertain)
            assertEquals(ModelLoadState.MISSING.name, result.modelStatusLabel)
        } finally {
            classifier.close()
        }
    }
}

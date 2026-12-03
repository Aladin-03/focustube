package dev.aladins.focustube.data.remote

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.aladins.focustube.data.remote.youtube.AppSignature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The running app reads its own package and signing certificate (what the YouTube key headers send). */
@RunWith(AndroidJUnit4::class)
class AppSignatureTest {
    @Test
    fun readsThePackageAndA40CharacterUpperCaseSha1() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val signature = AppSignature.of(context)
        assertEquals(context.packageName, signature.packageName)
        assertTrue(signature.certSha1.orEmpty(), signature.certSha1.orEmpty().matches(Regex("[0-9A-F]{40}")))
    }
}

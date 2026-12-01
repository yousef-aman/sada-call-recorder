package app.sada.recorder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineIdentityTest {
    private val apk = "/data/app/~~a==/app.sada-b==/base.apk"

    @Test
    fun sameApkMatches() {
        assertTrue(EngineIdentity.matches(apk, apk))
    }

    @Test
    fun apkFromAnotherInstallDoesNotMatch() {
        assertFalse(EngineIdentity.matches("/data/app/~~c==/app.sada-d==/base.apk", apk))
    }

    @Test
    fun unknownApkDoesNotMatch() {
        assertFalse(EngineIdentity.matches(null, apk))
    }
}

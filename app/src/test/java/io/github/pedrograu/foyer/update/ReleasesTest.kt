package io.github.pedrograu.foyer.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {

    private fun release(tag: String, vararg assets: String, extra: String = "") =
        """{"tag_name":"$tag",$extra"assets":[${assets.joinToString(",") {
            """{"name":"$it","browser_download_url":"https://evil.example/$it"}"""
        }}]}"""

    @Test
    fun readsTheVersionedApkFromThisRepository() {
        val json = release("v0.3.0", "foyer-0.3.0.apk", "foyer.apk", "SHA256SUMS")
        assertEquals(
            Release("0.3.0", "https://github.com/pedrograu/foyer/releases/download/v0.3.0/foyer-0.3.0.apk"),
            Releases.parseLatest(json),
        )
    }

    @Test
    fun ignoresReleasesWithoutTheirApkOrWithAnOddTag() {
        assertNull(Releases.parseLatest(release("v0.3.0", "foyer.apk")))
        assertNull(Releases.parseLatest(release("v0.3.0", "foyer-0.2.0.apk")))
        assertNull(Releases.parseLatest(release("nightly", "foyer-nightly.apk")))
        assertNull(Releases.parseLatest(release("v0.3", "foyer-0.3.apk")))
        assertNull(Releases.parseLatest(release("v../../x.1.2", "foyer-../../x.1.2.apk")))
    }

    @Test
    fun ignoresDraftsAndPrereleases() {
        assertNull(Releases.parseLatest(release("v0.3.0", "foyer-0.3.0.apk", extra = """"prerelease":true,""")))
        assertNull(Releases.parseLatest(release("v0.3.0", "foyer-0.3.0.apk", extra = """"draft":true,""")))
    }

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(Releases.isNewer("0.10.0", "0.9.9"))
        assertTrue(Releases.isNewer("1.0.0", "0.99.99"))
        assertTrue(Releases.isNewer("0.2.1", "0.2.0"))
        assertFalse(Releases.isNewer("0.2.0", "0.2.0"))
        assertFalse(Releases.isNewer("0.1.9", "0.2.0"))
        assertFalse(Releases.isNewer("0.3.0", "0.2.0-debug"))
        assertFalse(Releases.isNewer("0.3.0-rc1", "0.2.0"))
    }

    @Test
    fun hashesLikeShasum() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Releases.sha256Hex("abc".toByteArray()),
        )
    }
}

package com.hypedmike.whatsapphelper.features.app_update.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReleaseTest {
    private fun release(assets: String) = JSONObject("""{"tag_name":"v1.0.14","assets":[$assets]}""")

    @Test
    fun readsTheApkOfARelease() {
        val json = release(
            """{"name":"notes.txt","size":1,"browser_download_url":"https://example.com/notes.txt"},
            {"name":"dead-utils-1.0.14.apk","size":33713065,"digest":"sha256:f01e",
            "browser_download_url":"https://example.com/dead-utils-1.0.14.apk"}"""
        )
        assertEquals(
            AppRelease("1.0.14", "https://example.com/dead-utils-1.0.14.apk", 33713065, "f01e"),
            parseRelease(json)
        )
    }

    @Test
    fun ignoresReleasesThatCannotBeInstalledOrChecked() {
        assertNull(parseRelease(release("")))
        val noDigest =
            """{"name":"a.apk","size":1,"digest":null,"browser_download_url":"https://example.com/a"}"""
        assertNull(parseRelease(release(noDigest)))
    }

    @Test
    fun comparesVersionsByNumber() {
        assertTrue(isNewerVersion("1.0.10", current = "1.0.9"))
        assertTrue(isNewerVersion("1.1", current = "1.0.99"))
        assertFalse(isNewerVersion("1.0.14", current = "1.0.14"))
        assertFalse(isNewerVersion("1.0.9", current = "1.0.10"))
        assertFalse(isNewerVersion("1.0.0", current = "1.0"))
        assertFalse(isNewerVersion("nightly", current = "1.0.14"))
        assertFalse(isNewerVersion("1.0.14", current = ""))
    }
}

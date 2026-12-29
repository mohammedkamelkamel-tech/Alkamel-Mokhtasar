package com.example

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.SiteActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SiteActionsRobolectricTest {

    @Test
    fun `normalizeSiteUrl preserves explicit http and https`() {
        assertEquals("https://example.com/login", SiteActions.normalizeSiteUrl("https://example.com/login").toString())
        assertEquals("http://192.168.1.1/admin", SiteActions.normalizeSiteUrl("http://192.168.1.1/admin").toString())
    }

    @Test
    fun `normalizeSiteUrl prefixes https for domains and http for LAN IPs and localhost`() {
        assertEquals("https://portal.example.org", SiteActions.normalizeSiteUrl("portal.example.org").toString())
        assertEquals("http://192.168.1.1", SiteActions.normalizeSiteUrl("192.168.1.1").toString())
        assertEquals("http://10.0.0.1:8080/panel", SiteActions.normalizeSiteUrl("10.0.0.1:8080/panel").toString())
        assertEquals("http://localhost:3000", SiteActions.normalizeSiteUrl("localhost:3000").toString())
    }

    @Test
    fun `normalizeSiteUrl rejects unsafe and malformed URLs`() {
        assertNull(SiteActions.normalizeSiteUrl(""))
        assertNull(SiteActions.normalizeSiteUrl("   "))
        assertNull(SiteActions.normalizeSiteUrl("javascript:alert(1)"))
        assertNull(SiteActions.normalizeSiteUrl("file:///etc/passwd"))
        assertNull(SiteActions.normalizeSiteUrl("data:text/html,<h1>x</h1>"))
        assertNull(SiteActions.normalizeSiteUrl("intent://scan/#Intent;end"))
        assertNull(SiteActions.normalizeSiteUrl("ftp://files.example.com"))
    }

    @Test
    fun `copyToClipboard marks passwords as sensitive on Android 13 plus`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        assertTrue(SiteActions.copyToClipboard(context, "كلمة المرور", "S3cret#2026", isSensitive = true))
        val passwordClip = clipboard.primaryClip!!
        assertEquals("S3cret#2026", passwordClip.getItemAt(0).text.toString())
        assertTrue(passwordClip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true)

        assertTrue(SiteActions.copyToClipboard(context, "اسم المستخدم", "mohammed", isSensitive = false))
        val userClip = clipboard.primaryClip!!
        assertEquals("mohammed", userClip.getItemAt(0).text.toString())
        assertFalse(userClip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true)
    }
}

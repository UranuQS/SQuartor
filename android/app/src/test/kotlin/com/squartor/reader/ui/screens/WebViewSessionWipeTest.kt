package com.squartor.reader.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewSessionWipeTest {

    @Test
    fun syntheticWipeUrl_detectsAndBuildsMatchingOrigin() {
        val built = buildSyntheticWipeUrl("https://sub.example.test/sign-in?next=%2F")
        assertEquals("https://sub.example.test$WEBVIEW_SYNTHETIC_WIPE_PATH", built)
        assertTrue(isSyntheticWipeUrl(built))
        assertFalse(isSyntheticWipeUrl("https://sub.example.test/sign-in"))
    }

    @Test
    fun expandHostsForSessionWipe_includesApexAndCommonAuthSubdomains_skipsIpv4() {
        val hosts = expandHostsForSessionWipe(listOf("https://sub.example.test/path", "192.168.1.10"))
        assertTrue(hosts.contains("sub.example.test"))
        assertTrue(hosts.contains("example.test"))
        assertTrue(hosts.contains("www.example.test"))
        assertTrue(hosts.contains("api.example.test"))
        assertTrue(hosts.contains("auth.example.test"))
        assertTrue(hosts.contains("192.168.1.10"))
        assertFalse(hosts.contains("1.10"))
    }

    @Test
    fun syntheticWipeHtml_clearsAllStorageLayersAndEmitsCompletionMarker() {
        val html = buildSyntheticWipeHtml("sub.example.test")
        assertTrue(html.contains("localStorage.clear()"))
        assertTrue(html.contains("sessionStorage.clear()"))
        assertTrue(html.contains("indexedDB.databases"))
        assertTrue(html.contains("deleteDatabase"))
        assertTrue(html.contains("caches.keys"))
        assertTrue(html.contains("serviceWorker.getRegistrations"))
        assertTrue(html.contains(WEBVIEW_WIPE_DONE_MARKER))
    }

    @Test
    fun extractAutofillWebDomain_normalizesLinkDomainAndFallbackUrl() {
        assertEquals(
            "reader.example.test",
            extractAutofillWebDomain(listOf("https://reader.example.test/comics"), ""),
        )
        assertEquals(
            "portal.example.test",
            extractAutofillWebDomain(emptyList(), "https://portal.example.test/login"),
        )
        assertNull(extractAutofillWebDomain(listOf("invalid host"), ""))
    }
}

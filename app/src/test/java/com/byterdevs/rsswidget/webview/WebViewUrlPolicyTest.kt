package com.byterdevs.rsswidget.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewUrlPolicyTest {
    @Test
    fun sameHostAndSubdomainsStayInWebView() {
        assertTrue(isSameSiteHost("www.nytimes.com", "www.nytimes.com"))
        assertTrue(isSameSiteHost("www.nytimes.com", "myaccount.nytimes.com"))
        assertTrue(isSameSiteHost("news.bbc.co.uk", "login.bbc.co.uk"))
    }

    @Test
    fun externalHostsOpenOutsideWebView() {
        assertFalse(isSameSiteHost("www.nytimes.com", "example.com"))
        assertFalse(isSameSiteHost("www.nytimes.com", "notnytimes.com"))
        assertFalse(isSameSiteHost(null, "www.nytimes.com"))
    }

    @Test
    fun sameSiteNavigationRequiresExplicitSourceAction() {
        assertFalse(shouldKeepNavigationInWebView(false, "www.nytimes.com", "www.nytimes.com"))
        assertFalse(shouldKeepNavigationInWebView(false, "www.nytimes.com", "myaccount.nytimes.com"))
        assertTrue(shouldKeepNavigationInWebView(true, "www.nytimes.com", "myaccount.nytimes.com"))
        assertFalse(shouldKeepNavigationInWebView(true, "www.nytimes.com", "example.com"))
    }

    @Test
    fun registrableDomainHandlesMultiPartSuffixes() {
        assertEquals("nytimes.com", registrableDomain("myaccount.nytimes.com"))
        assertEquals("bbc.co.uk", registrableDomain("news.bbc.co.uk"))
        assertEquals("localhost", registrableDomain("localhost"))
    }
}

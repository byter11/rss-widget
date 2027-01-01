package com.byterdevs.rsswidget.webview

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewUrlPolicyTest {
    @Test
    fun sameSiteIncludesSubdomains() {
        assertTrue(isSameSiteHost("www.nytimes.com", "myaccount.nytimes.com"))
        assertTrue(isSameSiteHost("news.bbc.co.uk", "www.bbc.co.uk"))
    }

    @Test
    fun crossSiteDetected() {
        assertFalse(isSameSiteHost("www.nytimes.com", "example.com"))
        assertFalse(isSameSiteHost("www.nytimes.com", "notnytimes.com"))
    }
}

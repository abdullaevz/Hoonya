package app.honya.browser

import android.webkit.WebViewClient
import app.honya.browser.browser.PageProblem
import app.honya.browser.browser.pageProblemOf
import org.junit.Assert.assertEquals
import org.junit.Test

class PageFailureTest {
    @Test fun namesTheReasonAPageDidNotOpen() {
        assertEquals(PageProblem.NoAnswer, pageProblemOf(WebViewClient.ERROR_CONNECT, isOnline = true))
        assertEquals(PageProblem.NotFound, pageProblemOf(WebViewClient.ERROR_HOST_LOOKUP, isOnline = true))
        assertEquals(PageProblem.Other, pageProblemOf(WebViewClient.ERROR_UNKNOWN, isOnline = true))
    }

    @Test fun blamesTheConnectionBeforeTheSite() {
        assertEquals(PageProblem.Offline, pageProblemOf(WebViewClient.ERROR_HOST_LOOKUP, isOnline = false))
    }
}

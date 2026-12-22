package app.honya.browser

import app.honya.browser.browser.resolveAddress
import app.honya.browser.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class AddressTest {
    private fun resolve(text: String) = resolveAddress(text, SearchEngine.Google)

    @Test fun keepsFullAddresses() = assertEquals("http://a.com/x?y=1", resolve(" http://a.com/x?y=1 "))
    @Test fun addsHttpsToDomains() = assertEquals("https://ja.wikipedia.org/wiki/本", resolve("ja.wikipedia.org/wiki/本"))
    @Test fun acceptsJapaneseDomains() = assertEquals("https://日本語.jp", resolve("日本語.jp"))
    @Test fun usesHttpForLocalHosts() = assertEquals("http://10.0.2.2:8000/a", resolve("10.0.2.2:8000/a"))
    @Test fun searchesWords() = assertEquals("https://www.google.com/search?q=one+piece+%E6%BC%AB%E7%94%BB", resolve("one piece 漫画"))
    @Test fun searchesSentencesWithDots() = assertEquals("https://www.google.com/search?q=what+is+node.js", resolve("what is node.js"))
    @Test fun searchesOtherSchemes() = assertEquals("https://www.google.com/search?q=javascript%3Aalert%281%29", resolve("javascript:alert(1)"))
    @Test fun ignoresBlank() = assertEquals(null, resolve("  "))
}

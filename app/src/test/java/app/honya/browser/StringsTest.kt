package app.honya.browser

import app.honya.browser.data.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StringsTest {
    /** Every text of one language with the values it expects, such as %1$s. */
    private fun textsOf(folder: String): Map<String, List<String>> {
        val file = listOf("src/main/res", "app/src/main/res").map { File(it, "$folder/strings.xml") }.first { it.exists() }
        return Regex("<string name=\"(\\w+)\"([^>]*)>(.*?)</string>").findAll(file.readText())
            .filterNot { "translatable=\"false\"" in it.groupValues[2] }
            .associate { it.groupValues[1] to Regex("%(\\d\\$[sd]|%)").findAll(it.groupValues[3]).map { part -> part.value }.sorted().toList() }
    }

    @Test fun everyMenuLanguageHasEveryText() {
        val english = textsOf("values")
        assertTrue(english.size > 100)
        assertEquals(english, textsOf("values-tr"))
        assertEquals(english, textsOf("values-az"))
        assertEquals(setOf("az", "tr", "en"), AppLanguage.entries.map { it.tag }.toSet())
    }
}

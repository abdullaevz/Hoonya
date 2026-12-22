package app.honya.browser

import app.honya.browser.translate.Direction
import app.honya.browser.translate.Language.Chinese
import app.honya.browser.translate.Language.Companion.fromTag
import app.honya.browser.translate.Language.English
import app.honya.browser.translate.Language.Japanese
import app.honya.browser.translate.Language.Turkish
import app.honya.browser.translate.splitSentences
import org.junit.Assert.assertEquals
import org.junit.Test

class TranslateTest {
    @Test fun sameLanguageOnBothSidesSwaps() {
        assertEquals(Direction(Turkish, Japanese), Direction(Japanese, Turkish).withSource(Turkish))
        assertEquals(Direction(Turkish, Japanese), Direction(Japanese, Turkish).withTarget(Japanese))
    }

    @Test fun choosingTheTargetWhileDetectingStillLeavesTwoLanguages() {
        assertEquals(Direction(Turkish, English), Direction(null, Turkish).withSource(Turkish))
        assertEquals(Direction(English, Turkish), Direction(null, English).withSource(English))
    }

    @Test fun swapNeedsAKnownSource() {
        assertEquals(Direction(Turkish, Japanese), Direction(Japanese, Turkish).swapped())
        assertEquals(Direction(null, Turkish), Direction(null, Turkish).swapped())
    }

    @Test fun readsLanguageTags() {
        assertEquals(Chinese, fromTag("zh-Hant-TW"))
        assertEquals(English, fromTag("en_US"))
        assertEquals(null, fromTag("de"))
        assertEquals(null, fromTag(""))
    }

    @Test fun splitsSentences() {
        assertEquals(listOf("本を読む。", "楽しい！"), splitSentences("本を読む。楽しい！", Japanese))
        assertEquals(listOf("One day.", "Then two?"), splitSentences("One day. Then two?", English))
        assertEquals(listOf("Menu"), splitSentences("Menu", English))
    }
}

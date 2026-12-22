package app.honya.browser.translate

import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

class MlKitTranslator : TextTranslator {
    override val choice = TranslatorChoice.MlKit
    private var open: Pair<Pair<Language, Language>, Translator>? = null

    override suspend fun translate(text: String, from: Language, to: Language): String =
        translatorFor(from, to).translate(text).await()

    /** Models take a lot of memory, so only the pair in use stays loaded. */
    @Synchronized
    private fun translatorFor(from: Language, to: Language): Translator {
        val pair = from to to
        open?.let { (openPair, translator) ->
            if (openPair == pair) return translator
            translator.close()
        }
        val translator = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(from.code).setTargetLanguage(to.code).build(),
        )
        open = pair to translator
        return translator
    }
}

package app.honya.browser.translate

import com.google.mlkit.nl.languageid.LanguageIdentification
import kotlinx.coroutines.tasks.await

sealed interface Detection {
    data class Found(val language: Language) : Detection
    data object Unsupported : Detection
    data object Unknown : Detection
}

class LanguageDetector {
    private val client = LanguageIdentification.getClient()

    suspend fun detect(sample: String, pageTag: String): Detection {
        val tag = runCatching { client.identifyLanguage(sample).await() }.getOrDefault("und")
        if (tag == "und") {
            return Language.fromTag(pageTag)?.let(Detection::Found) ?: Detection.Unknown
        }
        // Romanised text ("ja-Latn") is not something the ja model can read.
        if (tag.endsWith("-Latn")) return Detection.Unsupported
        return Language.fromTag(tag)?.let(Detection::Found) ?: Detection.Unsupported
    }
}

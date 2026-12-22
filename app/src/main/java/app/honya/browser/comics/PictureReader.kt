package app.honya.browser.comics

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.util.Log
import app.honya.browser.translate.Language
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Which program reads the text in comics. The reader can choose; both together miss the least. */
enum class ReaderChoice { Both, MlKit, Paddle }

/** Finds lines of text in a picture. */
class PictureReader(assets: AssetManager) {
    private val mlKit = MlKitReader()
    private val paddle = PaddleReader(assets)

    /** Lets go of the reader that [choice] does not use, so it does not hold memory for nothing. */
    fun keepOnly(choice: ReaderChoice) {
        if (choice == ReaderChoice.MlKit) paddle.release()
        if (choice == ReaderChoice.Paddle) mlKit.release()
    }

    suspend fun read(picture: Bitmap, language: Language, choice: ReaderChoice): List<TextLine> = when (choice) {
        ReaderChoice.MlKit -> mlKit.read(picture, language)
        ReaderChoice.Paddle -> withContext(Dispatchers.Default) { paddle.read(picture, language) }
        ReaderChoice.Both -> coroutineScope {
            val first = async { orNothing { mlKit.read(picture, language) } }
            val second = async(Dispatchers.Default) { orNothing { paddle.read(picture, language) } }
            val a = first.await()
            val b = second.await()
            if (a == null && b == null) throw IllegalStateException("no reader worked")
            combineReadings(a.orEmpty(), b.orEmpty())
        }
    }

    /** One reader failing must not take the other one's result away. */
    private suspend fun orNothing(read: suspend () -> List<TextLine>): List<TextLine>? = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Honya", "a text reader failed", e)
        null
    }

    /** The first use loads the models, which takes seconds, so it is done before a page needs them. */
    suspend fun warmUp(language: Language, choice: ReaderChoice) {
        runCatching { read(Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888), language, choice) }
    }
}

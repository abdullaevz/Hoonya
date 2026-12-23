package app.honya.browser.comics

import android.graphics.Bitmap
import app.honya.browser.translate.Language
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

/** Reads text with Google ML Kit. */
class MlKitReader {
    private val latin by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val japanese by lazy { TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()) }
    private val chinese by lazy { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) }

    suspend fun read(picture: Bitmap, language: Language): List<TextLine> =
        readerFor(language).process(InputImage.fromBitmap(picture, 0)).await()
            .textBlocks.flatMap { it.lines }.flatMap(::toLines)

    private fun readerFor(language: Language): TextRecognizer = when (language) {
        Language.Japanese -> japanese
        Language.Chinese -> chinese
        else -> latin
    }

    private fun toLines(line: Text.Line): List<TextLine> {
        val box = line.boundingBox ?: return emptyList()
        val isColumn = box.height() > box.width() * 1.6
        // Slanted text is lettering drawn into the art: signs, clothes, sound effects.
        if (!isColumn && abs(line.angle) > 20) return emptyList()
        if (isColumn || line.elements.size < 2) return listOf(TextLine(line.text, Box(box.left, box.top, box.right, box.bottom), line.confidence, line.angle))

        // Two balloons side by side can be read as one line. A wide gap gives that away.
        val pieces = mutableListOf<MutableList<Text.Element>>()
        for (element in line.elements) {
            val last = pieces.lastOrNull()?.last()?.boundingBox
            val here = element.boundingBox ?: continue
            if (last != null && here.left - last.right <= box.height() * 1.3) pieces.last().add(element)
            else pieces.add(mutableListOf(element))
        }
        if (pieces.size < 2) return listOf(TextLine(line.text, Box(box.left, box.top, box.right, box.bottom), line.confidence, line.angle))
        return pieces.map { piece ->
            val area = piece.mapNotNull { it.boundingBox }.map { Box(it.left, it.top, it.right, it.bottom) }.reduce(Box::union)
            TextLine(piece.joinToString(" ") { it.text }, area, line.confidence)
        }
    }
}

package io.github.idarkdeveloper.mizan.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.concurrent.thread

/*
 * Reading the text of a shared report image, on the phone, with ML Kit (the web shell's ShareBridgePlugin.java).
 * The image is never stored or sent anywhere.
 */

/** [done] gets the lines with their boxes, or null when the image could not be opened or read. Tests give a fake. */
fun interface ReportReader { fun read(context: Context, image: Uri, done: (List<ScaleLine>?) -> Unit) }

object MlKitReportReader : ReportReader {
    override fun read(context: Context, image: Uri, done: (List<ScaleLine>?) -> Unit) {
        thread(name = "report-reader") {                       // decoding the picture takes a moment
            val main = context.mainExecutor
            try {
                val input = InputImage.fromFilePath(context, image)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(input)
                    .addOnSuccessListener(main) { text ->
                        done(text.textBlocks.flatMap { it.lines }.mapNotNull { line -> line.boundingBox?.let { ScaleLine(line.text, it.left, it.top, it.width(), it.height()) } })
                    }
                    .addOnFailureListener(main) { done(null) }
                    .addOnCompleteListener(main) { recognizer.close() }
            } catch (e: Throwable) {                           // a broken or huge image, or no permission to read it
                main.execute { done(null) }
            }
        }
    }
}

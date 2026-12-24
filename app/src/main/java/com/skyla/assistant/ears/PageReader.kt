package com.skyla.assistant.ears

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.skyla.assistant.brain.Timetable
import com.skyla.assistant.core.SkylaLog
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

object PageReader {
    data class Page(val text: String, val boxes: List<Timetable.Box>)

    suspend fun read(ctx: Context, uri: Uri): Page? {
        val image = runCatching { InputImage.fromFilePath(ctx, uri) }.onFailure { SkylaLog.error("PAGE", it) }.getOrNull() ?: return null
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return suspendCancellableCoroutine { c ->
            client.process(image).addOnSuccessListener { r ->
                val boxes = r.textBlocks.flatMap { it.lines }.mapNotNull { l -> l.boundingBox?.let { b -> Timetable.Box(l.text, b.left, b.top, b.right, b.bottom) } }
                client.close()
                c.resume(Page(r.textBlocks.joinToString("\n\n") { b -> b.lines.joinToString(" ") { it.text } }, boxes))
            }.addOnFailureListener { t ->
                SkylaLog.error("PAGE", t)
                client.close()
                c.resume(null)
            }
        }
    }
}

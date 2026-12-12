package com.skyla.assistant.voice

import android.content.Context
import com.skyla.assistant.core.Prefs
import java.io.File

data class VoiceInfo(
    val id: String,
    val name: String,
    val vibe: String,
    val sizeMb: Int,
    val builtin: Boolean = false
)

object VoiceCatalog {
    val voices = listOf(
        VoiceInfo(Prefs.VOICE_BUILTIN, "Skyla (Hi-Fi)", "Bright, high and lively. The default Skyla voice.", 0, builtin = true),
        VoiceInfo("en_US-amy-medium", "Amy", "Friendly, warm American girl next door.", 63),
        VoiceInfo("en_GB-jenny_dioco-medium", "Jenny", "Young, soft British accent.", 63),
        VoiceInfo("en_US-kristin-medium", "Kristin", "Calm, lower and smooth.", 63),
        VoiceInfo("en_GB-cori-medium", "Cori", "Clear, crisp British narrator.", 63),
        VoiceInfo("en_GB-alba-medium", "Alba", "Gentle Scottish accent.", 63),
        VoiceInfo("en_US-lessac-medium", "Lessac", "Polished, newsreader style.", 63),
        VoiceInfo("en_GB-southern_english_female-medium", "Rosie", "Southern English, cheerful.", 63)
    )

    fun dir(context: Context, id: String): File = File(context.filesDir, "voices/$id")

    fun modelFile(context: Context, id: String) = File(dir(context, id), "$id.onnx")

    fun tokensFile(context: Context, id: String) = File(dir(context, id), "tokens.txt")

    fun isReady(context: Context, v: VoiceInfo): Boolean =
        v.builtin || (modelFile(context, v.id).exists() && tokensFile(context, v.id).exists())

    fun modelUrl(id: String) = "https://huggingface.co/csukuangfj/vits-piper-$id/resolve/main/$id.onnx"

    fun tokensUrl(id: String) = "https://huggingface.co/csukuangfj/vits-piper-$id/resolve/main/tokens.txt"

    fun nameOf(id: String) = voices.firstOrNull { it.id == id }?.name ?: "Skyla"
}

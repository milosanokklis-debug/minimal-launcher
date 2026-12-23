package dev.milo.minimal.victoria

import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.NUMBER
import dev.milo.minimal.theme.ThemeIcons
import kotlin.math.roundToInt
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A part of a theme that the Victoria file does not carry. */
enum class NotTaken {
    BACKGROUND, DIM_TEXT, ACCENT, DIVIDER, FONT_WEIGHT, HEADER_SIZE, CLOCK_SIZE, DATE_SIZE, CLOCK_STYLE, ALIGNMENT,

    /** From here on only when the theme has it. */
    FONT_FAMILY, MONO_ICONS, SIZE_CLAMPED,
}

sealed interface VictoriaResult {
    data class Converted(val text: String, val notTaken: List<NotTaken>) : VictoriaResult

    /** [reason] is one line that can be shown to the user. */
    data class Refused(val reason: String) : VictoriaResult
}

private const val APP = "Victoria Launcher"

private val FONTS = mapOf("sans" to "SANS_SERIF", "serif" to "SERIF", "mono" to "MONOSPACE")

/**
 * [export], a Victoria settings export, with its look keys set from [theme]; everything else stays as it was. The
 * mapping is the one of `docs/victoria.md`. Never throws.
 */
fun convertVictoriaExport(export: String, theme: MinimalTheme): VictoriaResult = try {
    convert(Json.parseToJsonElement(export.removePrefix("\uFEFF")), theme)
} catch (e: SerializationException) {
    VictoriaResult.Refused("not JSON: ${e.message.orEmpty().lineSequence().first()}")
} catch (_: StackOverflowError) {
    VictoriaResult.Refused("not JSON: nested too deeply")
}

/** The parser lets a bare word through, which would be written back as it is. */
private fun JsonElement.isJson(): Boolean = when (this) {
    is JsonObject -> values.all { it.isJson() }
    is JsonArray -> all { it.isJson() }
    is JsonPrimitive -> isString || content in setOf("true", "false", "null") || NUMBER.matches(content)
}

private fun convert(file: JsonElement, theme: MinimalTheme): VictoriaResult {
    if (file !is JsonObject) return VictoriaResult.Refused("not a JSON object")
    if (!file.isJson()) return VictoriaResult.Refused("not JSON: a value is a word without quotes")
    val format = file["format"] as? JsonPrimitive
    if (format == null || format.isString || format.content != "1") {
        return VictoriaResult.Refused("format is not 1: not a settings export this app knows")
    }
    if (file["app"] != JsonPrimitive(APP)) return VictoriaResult.Refused("app is not \"$APP\"")
    val values = file["values"] as? JsonObject ?: return VictoriaResult.Refused("values is not an object")

    var clamped = false
    fun size(dp: Float, range: IntRange): Int {
        val rounded = dp.roundToInt()
        if (rounded !in range) clamped = true
        return rounded.coerceIn(range)
    }
    val icons = theme.icons != ThemeIcons.NONE
    val look = mapOf(
        "text_color_mode" to entry("string", JsonPrimitive("CUSTOM")),
        "text_color_custom" to entry("int", JsonPrimitive(argb(theme.colors.text))),
        "dim_color" to entry("int", JsonPrimitive(argb(theme.colors.background) or OPAQUE)),
        "font" to entry("string", JsonPrimitive(FONTS[theme.font.family] ?: "SANS_SERIF")),
        "show_app_icons" to entry("boolean", JsonPrimitive(icons)),
        "show_favorite_icons" to entry("boolean", JsonPrimitive(icons)),
        "label_size_sp" to entry("int", JsonPrimitive(size(theme.font.labelSp, 10..28))),
        "item_spacing_dp" to entry("int", JsonPrimitive(size(theme.spacing.rowDp, 0..40))),
        "side_padding_dp" to entry("int", JsonPrimitive(size(theme.spacing.edgeDp, 0..64))),
    )
    val notTaken = NotTaken.entries.filter {
        when (it) {
            NotTaken.FONT_FAMILY -> theme.font.family !in FONTS
            NotTaken.MONO_ICONS -> theme.icons == ThemeIcons.MONO
            NotTaken.SIZE_CLAMPED -> clamped
            else -> true
        }
    }
    val converted = JsonObject(file + ("values" to JsonObject(values + look)))
    return VictoriaResult.Converted(converted.toString(), notTaken)
}

private const val OPAQUE = 0xFF shl 24

private fun argb(color: String): Int {
    val value = color.drop(1).toLong(16).toInt()
    return if (color.length == "#RRGGBB".length) value or OPAQUE else value
}

private fun entry(type: String, value: JsonPrimitive) = buildJsonObject {
    put("type", type)
    put("value", value)
}

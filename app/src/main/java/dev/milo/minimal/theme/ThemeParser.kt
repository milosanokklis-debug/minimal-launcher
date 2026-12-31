@file:OptIn(ExperimentalSerializationApi::class)

package dev.milo.minimal.theme

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

sealed interface ParsedTheme {
    data class Valid(val theme: MinimalTheme) : ParsedTheme

    /** [reason] is one line that can be shown to the user. */
    data class Refused(val reason: String) : ParsedTheme
}

/** Reads a theme file; the rules are the ones of `docs/theme-schema.json`. */
object ThemeParser {
    /** Fields the file leaves out come from [MinimalTheme.BuiltIn]. Never throws. */
    fun parse(text: String): ParsedTheme = try {
        ParsedTheme.Valid(read(text.removePrefix("\uFEFF")))
    } catch (refusal: Refusal) {
        ParsedTheme.Refused(refusal.reason)
    }
}

private class Refusal(val reason: String) : Exception(reason)

internal const val MAX_THEME_KILOBYTES = 64
private const val MAX_SHOWN = 40

private val json = Json { ignoreUnknownKeys = true }
private val ID = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")
internal val NUMBER = Regex("-?[0-9]+(\\.[0-9]+)?([eE][+-]?[0-9]+)?")

private class Rule(val allowed: String, val accepts: (JsonPrimitive) -> Boolean)

private fun textRule(allowed: String, accepts: (String) -> Boolean) =
    Rule(allowed) { it.isString && accepts(it.content) }

private fun choiceRule(choices: KSerializer<*>): Rule {
    val names = choices.descriptor.elementNames.toList()
    return textRule("one of ${names.joinToString()}") { it in names }
}

private fun numberRule(allowed: String, accepts: (Float) -> Boolean) = Rule(allowed) {
    val number = it.content.takeIf { text -> !it.isString && NUMBER.matches(text) }?.toFloat()
    number != null && number.isFinite() && accepts(number)
}

private val idRule = textRule("1 to 64 letters, digits, - or _, starting with a letter or digit", ID::matches)
private val anyText = textRule("a non-empty text", String::isNotBlank)
private val color = textRule("#RRGGBB or #AARRGGBB", ::isThemeColor)
private val sp = numberRule("a number above 0") { it > 0 }
private val dp = numberRule("a number, 0 or more") { it >= 0 }

private val rules = mapOf(
    "name" to anyText,
    "colors.background" to color,
    "colors.text" to color,
    "colors.dimText" to color,
    "colors.accent" to color,
    "colors.divider" to color,
    "backgroundMode" to choiceRule(BackgroundMode.serializer()),
    "backdrop" to choiceRule(ThemeBackdrop.serializer()),
    "font.family" to anyText,
    "font.weight" to choiceRule(ThemeWeight.serializer()),
    "font.labelSp" to sp,
    "font.headerSp" to sp,
    "font.clockSp" to sp,
    "font.dateSp" to sp,
    "clock.style" to anyText,
    "icons" to choiceRule(ThemeIcons.serializer()),
    "alignment" to choiceRule(ThemeAlignment.serializer()),
    "spacing.edgeDp" to dp,
    "spacing.rowDp" to dp,
)

private fun read(text: String): MinimalTheme {
    if (text.encodeToByteArray().size > MAX_THEME_KILOBYTES * 1024) refuse("larger than $MAX_THEME_KILOBYTES KB")
    val file = parseJson(text) as? JsonObject ?: refuse("not a JSON object")
    checkSchemaVersion(file.given("schemaVersion"))
    val id = (file.given("id") ?: refuse("id is missing")).checked("id", idRule).content
    val fallback = json.encodeToJsonElement(MinimalTheme.BuiltIn.copy(id = id, name = id)).jsonObject
    return json.decodeFromJsonElement(merge(fallback, file - "schemaVersion" - "id"))
}

private fun parseJson(text: String): JsonElement = try {
    json.parseToJsonElement(text)
} catch (e: SerializationException) {
    refuse("not JSON: ${e.message.orEmpty().lineSequence().first()}")
} catch (_: StackOverflowError) {
    refuse("not JSON: nested too deeply")
}

private fun checkSchemaVersion(given: JsonElement?) {
    if (given == null) return
    val newest = MinimalTheme.BuiltIn.schemaVersion.toBigInteger()
    val version = (given as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toBigIntegerOrNull()
    if (version == null || version.signum() < 1) refuseValue("schemaVersion", given, "a whole number from 1")
    if (version > newest) refuse("schemaVersion $version is newer than $newest, the newest this app reads")
}

private fun merge(fallback: JsonObject, file: Map<String, JsonElement>, path: String = ""): JsonObject =
    JsonObject(
        fallback.mapValues { (key, default) ->
            val field = path + key
            val value = file.given(key)
            when {
                value == null -> default
                default is JsonObject ->
                    merge(default, value as? JsonObject ?: refuseValue(field, value, "an object"), "$field.")
                else -> value.checked(field, rules.getValue(field))
            }
        },
    )

private fun Map<String, JsonElement>.given(key: String) = get(key).takeUnless { it is JsonNull }

private fun JsonElement.checked(field: String, rule: Rule): JsonPrimitive =
    (this as? JsonPrimitive)?.takeIf(rule.accepts) ?: refuseValue(field, this, rule.allowed)

private fun refuseValue(field: String, value: JsonElement, allowed: String): Nothing {
    val shown = when (value) {
        is JsonObject -> "an object"
        is JsonPrimitive -> value.toString().let { if (it.length > MAX_SHOWN) it.take(MAX_SHOWN) + "..." else it }
        else -> "a list"
    }
    refuse("$field: $shown is not $allowed")
}

private fun refuse(reason: String): Nothing = throw Refusal(reason)

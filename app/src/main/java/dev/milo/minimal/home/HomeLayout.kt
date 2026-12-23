package dev.milo.minimal.home

import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppKey
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

private const val LAYOUT_VERSION = 1
private const val WIDGET_STEP_DP = 40
private val WIDGET_HEIGHTS_DP = 40..600
private val FORMAT = Json { ignoreUnknownKeys = true }

/** One entry of the home column. */
sealed interface HomeItem

/** An item this version understands; its `type` in the document is the serial name. */
@Serializable
sealed interface KnownItem : HomeItem

/** A favorite. */
@Serializable
@SerialName("app")
data class AppItem(@Serializable(AppKeySerializer::class) val app: AppKey) : KnownItem

@Serializable
@SerialName("folder")
data class FolderItem(
    val id: String,
    val name: String,
    val apps: List<@Serializable(AppKeySerializer::class) AppKey>,
) : KnownItem

@Serializable
@SerialName("widget")
data class WidgetItem(val id: Int, val provider: String, val heightDp: Int) : KnownItem {
    /** This widget at [heightDp], or the nearest height that is allowed. */
    fun withHeight(heightDp: Int) = copy(heightDp = heightDp.coerceIn(WIDGET_HEIGHTS_DP))
}

/** An item of a later version, or one with bad fields: never shown, written back as it was read. */
data class UnknownItem(val json: JsonElement) : HomeItem

internal object AppKeySerializer : KSerializer<AppKey> {
    override val descriptor = PrimitiveSerialDescriptor("AppKey", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: AppKey) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): AppKey {
        val text = decoder.decodeString()
        return AppKey.parse(text) ?: throw SerializationException("$text is not an app key")
    }
}

/** What the home column shows, top to bottom. Every edit returns a new layout, or this one when it does not apply. */
data class HomeLayout(val items: List<HomeItem> = emptyList()) {
    fun isFavorite(key: AppKey) = AppItem(key) in items

    fun toggleFavorite(key: AppKey) =
        HomeLayout(if (isFavorite(key)) items.filterNot { it == AppItem(key) } else items + AppItem(key))

    fun createFolder(id: String, name: String, apps: List<AppKey> = emptyList()) =
        HomeLayout(items + FolderItem(id, name, apps))

    fun renameFolder(id: String, name: String) = editFolder(id) { it.copy(name = name) }

    fun addToFolder(id: String, key: AppKey) = editFolder(id) { if (key in it.apps) it else it.copy(apps = it.apps + key) }

    fun removeFromFolder(id: String, key: AppKey) = editFolder(id) { it.copy(apps = it.apps - key) }

    fun moveInFolder(id: String, key: AppKey, target: AppKey) =
        editFolder(id) { it.copy(apps = it.apps.moved(key, target)) }

    /** Puts a widget at the end. It replaces one with its [id], which a backup of another phone can have left. */
    fun addWidget(id: Int, provider: String, heightDp: Int) = HomeLayout(
        items.filterNot { it is WidgetItem && it.id == id } +
            WidgetItem(id, provider, heightDp).withHeight(heightDp),
    )

    /** Makes the widget [steps] steps taller, or shorter when negative. */
    fun resizeWidget(id: Int, steps: Int) = HomeLayout(
        items.map {
            if (it is WidgetItem && it.id == id) {
                it.withHeight(it.heightDp + steps * WIDGET_STEP_DP)
            } else {
                it
            }
        },
    )

    fun widget(id: Int) = items.filterIsInstance<WidgetItem>().find { it.id == id }

    fun remove(item: HomeItem) = HomeLayout(items - item)

    /** Puts [item] in the place of [target]. Unknown items keep their index. */
    fun move(item: KnownItem, target: KnownItem): HomeLayout {
        val moved = items.filterIsInstance<KnownItem>().moved(item, target).iterator()
        return HomeLayout(items.map { if (it is KnownItem) moved.next() else it })
    }

    /** Drops apps whose package is gone from a profile that [installed] has other apps of. */
    fun prune(installed: List<AppEntry>): HomeLayout {
        val packages = installed.groupBy({ it.key.userSerial }, { it.key.packageName }).mapValues { it.value.toSet() }
        fun isGone(key: AppKey) = packages[key.userSerial]?.let { key.packageName !in it } ?: false
        return HomeLayout(
            items.filterNot { it is AppItem && isGone(it.app) }
                .map { if (it is FolderItem) it.copy(apps = it.apps.filterNot(::isGone)) else it },
        )
    }

    fun encode(): String = JsonObject(
        mapOf(
            "layoutVersion" to JsonPrimitive(LAYOUT_VERSION),
            "items" to JsonArray(
                items.map {
                    when (it) {
                        is KnownItem -> FORMAT.encodeToJsonElement(KnownItem.serializer(), it)
                        is UnknownItem -> it.json
                    }
                },
            ),
        ),
    ).toString()

    private fun editFolder(id: String, change: (FolderItem) -> FolderItem) =
        HomeLayout(items.map { if (it is FolderItem && it.id == id) change(it) else it })
}

private fun <T> List<T>.moved(item: T, target: T): List<T> {
    val from = indexOf(item)
    val to = indexOf(target)
    return if (from < 0 || to < 0) this else toMutableList().apply { add(to, removeAt(from)) }
}

/** A stored document as [layout], which is empty unless [state] is READABLE. */
data class StoredLayout(val layout: HomeLayout, val state: State) {
    /** NEWER must not be overwritten; BROKEN is not a layout document. */
    enum class State { READABLE, NEWER, BROKEN }
}

fun parseHomeLayout(text: String?): StoredLayout {
    if (text == null) return StoredLayout(HomeLayout(), StoredLayout.State.READABLE)
    val document = try {
        FORMAT.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
    val version = (document?.get("layoutVersion") as? JsonPrimitive)?.intOrNull
    val items = document?.get("items") as? JsonArray
    return when {
        version != null && version > LAYOUT_VERSION -> StoredLayout(HomeLayout(), StoredLayout.State.NEWER)
        version != LAYOUT_VERSION || items == null -> StoredLayout(HomeLayout(), StoredLayout.State.BROKEN)
        else -> StoredLayout(HomeLayout(items.map(::parseItem)), StoredLayout.State.READABLE)
    }
}

private fun parseItem(json: JsonElement): HomeItem = try {
    FORMAT.decodeFromJsonElement(KnownItem.serializer(), json)
} catch (_: IllegalArgumentException) {
    UnknownItem(json)
}

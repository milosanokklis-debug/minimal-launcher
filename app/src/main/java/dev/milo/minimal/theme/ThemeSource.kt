package dev.milo.minimal.theme

import android.content.res.AssetManager
import java.io.File

/** A theme file; [read] throws an IOException when it is unreadable. */
class ThemeFile(val name: String, val read: () -> String)

/** Where theme files come from: the phone, the APK, or a fake in tests. */
interface ThemeSource {
    fun files(): List<ThemeFile>
}

class FolderThemeSource(private val folder: File) : ThemeSource {
    override fun files() = folder.listFiles { file -> file.isFile && file.name.isThemeFileName() }.orEmpty()
        .map { file -> ThemeFile(file.name) { file.readText() } }
}

class AssetThemeSource(private val assets: AssetManager) : ThemeSource {
    override fun files() = assets.list(FOLDER).orEmpty()
        .filter { it.isThemeFileName() }
        .map { name -> ThemeFile(name) { assets.open("$FOLDER/$name").bufferedReader().use { it.readText() } } }

    private companion object {
        const val FOLDER = "themes"
    }
}

private fun String.isThemeFileName() = endsWith(".json")

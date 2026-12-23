package dev.milo.minimal.theme

import java.io.File

internal fun themeFolderProblems(folder: File): List<String> {
    val parsed = FolderThemeSource(folder).files().sortedBy { it.name }.map { it.name to it.parse() }
    if (parsed.isEmpty()) return listOf("$folder: no theme files")
    val refused = parsed.mapNotNull { (file, theme) -> (theme as? ParsedTheme.Refused)?.let { "$file: ${it.reason}" } }
    val shared = parsed
        .mapNotNull { (file, theme) -> (theme as? ParsedTheme.Valid)?.let { it.theme.id to file } }
        .groupBy({ (id, _) -> id }, { (_, file) -> file })
        .filterValues { it.size > 1 }
        .map { (id, files) -> "${files.joinToString()}: same id $id" }
    return refused + shared
}

# Using a theme in Victoria

[Victoria Launcher](https://github.com/adelmonte/victoria-launcher) cannot read Minimal themes, but it can import a
settings file. **Make Victoria file** takes your own Victoria settings export and saves a copy with the look of the
theme you use in Minimal, including your font size and text color options. Every other setting stays as it was.

Checked against Victoria v0.99.11 (commit 02d5459). A later version may name its settings differently.

## Steps

1. In Victoria: **Settings**, **Export settings**. Keep this file as your backup.
2. In Minimal: choose the theme, then long-press an empty place on the home screen, **Themes**,
   **Make Victoria file**. Pick the export and save the new file.
3. In Victoria: **Settings**, **Import settings**, and pick the new file. The import replaces all of Victoria's
   settings with what is in the file.
4. To see the theme's background color, raise **Home dim** in Victoria. Until then a theme with dark text, such as
   paper, can be hard to read over a dark wallpaper.

Minimal refuses a file that is not a Victoria export of format 1, and never changes the file you pick.

## What is set

| Victoria key | Value from the theme |
|---|---|
| `text_color_mode` | `CUSTOM` |
| `text_color_custom` | `colors.text` |
| `dim_color` | `colors.background`, fully opaque |
| `font` | `font.family`: sans is `SANS_SERIF`, serif is `SERIF`, mono is `MONOSPACE`, condensed or any other is `SANS_SERIF` |
| `show_app_icons` | `icons`: none is off, mono or original is on |
| `show_favorite_icons` | the same as `show_app_icons` |
| `label_size_sp` | `font.labelSp`, rounded, from 10 to 28 |
| `item_spacing_dp` | `spacing.rowDp`, rounded, from 0 to 40 |
| `side_padding_dp` | `spacing.edgeDp`, rounded, from 0 to 64 |

The icon size (`icon_size_dp`) stays as it was: themes have none.

## What is not taken

- Background opacity, and solid or wallpaper mode: raise Home dim in Victoria to show the color.
- Dim text, accent and divider colors.
- Font weight.
- Header, clock and date sizes, and the clock style.
- Alignment: set it in Victoria.
- A condensed or unknown font, which becomes sans serif.
- Mono icons: Victoria shows its own icon style.
- A size outside the ranges above is limited to the range.

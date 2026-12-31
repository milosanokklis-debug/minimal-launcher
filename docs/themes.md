# Writing a theme

A theme is one `.json` file of at most 64 KB. It sets the colors, fonts and spacing of the launcher.

## Starter

Copy this into `my-theme.json`, change `id` and `name`, then change what you like. These are the values of the
built-in `minimal` theme.

```json
{
  "schemaVersion": 1,
  "id": "my-theme",
  "name": "My theme",
  "colors": {
    "background": "#000000",
    "text": "#FFFFFF",
    "dimText": "#9E9E9E",
    "accent": "#FFFFFF",
    "divider": "#2A2A2A"
  },
  "backgroundMode": "solid",
  "font": {
    "family": "sans",
    "weight": "light",
    "labelSp": 20,
    "headerSp": 24,
    "clockSp": 64,
    "dateSp": 18
  },
  "clock": { "style": "large" },
  "icons": "none",
  "alignment": "start",
  "spacing": { "edgeDp": 24, "rowDp": 12 }
}
```

Only `id` is needed. This is a whole theme too: `{ "id": "amber", "colors": { "text": "#FFC107" } }`.

## The fields

A name with a dot is a field inside a group: `colors.text` is `text` inside `colors`.
Colors are `#RRGGBB`, or `#AARRGGBB` where the first two digits are the opacity (`00` clear, `FF` solid).
`sp` and `dp` are Android's size units; `sp` also follows the phone's font size.

### The theme

| Field | Allowed | Default | What it changes |
|---|---|---|---|
| `schemaVersion` | `1` | `1` | The version of this format. Nothing on screen. |
| `id` | 1 to 64 letters, digits, `-` or `_`, starting with a letter or digit | none, you must give one | Tells themes apart. A theme with the id of another takes its place. |
| `name` | any text that is not blank | the `id` | The name in the Themes list. |

### Colors

| Field | Allowed | Default | What it changes |
|---|---|---|---|
| `colors.background` | color | `#000000` | Behind the home screen, app list, settings, widget list, menus and pop-ups. With **Phone wallpaper**, the home screen and app list only get a see-through layer of it. A light color also makes the status bar icons dark. |
| `colors.text` | color | `#FFFFFF` | The clock, app and folder names, and most other text. |
| `colors.dimText` | color | `#9E9E9E` | The date, the letters at the edge, the search hint, "Empty folder", section titles and settings you have not chosen. With **Phone wallpaper**, the home screen and app list use a see-through `colors.text` instead. |
| `colors.accent` | color | `#FFFFFF` | Buttons such as **Import theme**, the chosen setting or theme, the letter you are touching and the typing cursor. |
| `colors.divider` | color | `#2A2A2A` | Thin borders, such as around menus and theme previews. |
| `backgroundMode` | `solid`, `wallpaper` | `solid` | `solid` paints `colors.background` and ignores its opacity. `wallpaper` lets your wallpaper show through it: `#AARRGGBB` uses its own opacity, `#RRGGBB` is half see-through. The home screen and app list follow **Background** instead, see below. |
| `backdrop` | `none`, `wallpaper`, `aquatic` | `none` | What is behind **every** page, see [below](#backdrops). |

**Background** in the launcher's settings decides what is behind the home screen and the app list:

- **Phone wallpaper**, the default, shows the wallpaper under `colors.background`, which is 20% to 70% opaque: as little
  as makes `colors.text` readable. A theme with `backgroundMode` `wallpaper` and an `#AARRGGBB` background keeps its own
  opacity.
- **Theme colour** paints `colors.background` solid, whatever the `backgroundMode`.

A theme with a `backdrop` brings its own background, so there **Background** does nothing and Settings says so. Your
choice is kept for other themes.

### Backdrops

`backdrop` puts one picture behind the home screen, app list, settings, themes and widget list. The built-in themes
**Wallpaper** and **Aquatic** use it:

- `wallpaper` shows the phone's bare wallpaper. The texts only have a soft shadow, black or white, whichever suits the
  text. Where Android tells the wallpaper's main color (Android 8.1 or newer), a light wallpaper gives dark text and a
  dark one light text, also when you change it. Otherwise the text has `colors.text`. On a wallpaper that is light in one
  place and dark in the next, no color is readable everywhere: choose a calm wallpaper, or a **Text color** that suits
  it. `colors.background` is not used.
- `aquatic` paints `colors.background` with a sea of ASCII letters on it. The waves have `colors.accent`, the fish,
  bubbles and sand `colors.dimText` and the plants `colors.divider`. Every text gets a plate, a small filled shape
  just behind it that looks like the water, so that its contrast is at least 4.5:1.

`colors.dimText` and `colors.accent` are made lighter or darker where they would be hard to read. The **Text color** you
choose in the settings stays as it is; the plates and shadows follow it. Over the bare wallpaper it also colors the
buttons, and it is kept apart from the color for the other themes, so black text for a light wallpaper does not make a
black theme unreadable. Settings shows it below the theme in the list too. Widgets keep their own colors and get no plate.

An older version of the app ignores `backdrop`, so give `backgroundMode` too.

### Fonts

| Field | Allowed | Default | What it changes |
|---|---|---|---|
| `font.family` | a name from [the list below](#font-names) | `sans` | The typeface of all text. Any other name shows as `sans`. |
| `font.weight` | `thin`, `light`, `normal`, `medium`, `bold` | `light` | How heavy the text is. |
| `font.labelSp` | number above 0 | `20` | App and folder names and most other text. App icons are as tall as this. |
| `font.headerSp` | number above 0 | `24` | The search field in the app list. |
| `font.clockSp` | number above 0 | `64` | The clock, and the big letter shown while you slide along the edge. |
| `font.dateSp` | number above 0 | `18` | The date, and the titles of pop-up questions. |

#### Font names

Give the name in small letters, such as `"font": { "family": "lora", "weight": "normal" }`.

| Name | Looks | Weights it can draw |
|---|---|---|
| `sans` | the phone's plain font | the phone's |
| `serif` | the phone's font with serifs | the phone's |
| `mono` | the phone's font with letters of one width | the phone's |
| `condensed` | the phone's narrow font | the phone's |
| `figtree` | clean and friendly | light to bold |
| `atkinson` | made to be easy to read, also with poor sight | thin to bold |
| `space-grotesk` | technical, a bit quirky | light to bold |
| `quicksand` | round | light to bold |
| `lora` | a book with serifs | normal to bold |
| `playfair` | an elegant headline | normal to bold |
| `jetbrains-mono` | code, letters of one width | thin to bold |
| `special-elite` | an old typewriter | normal; bold is made from it |
| `oswald` | tall and narrow | thin to bold |
| `caveat` | handwritten | normal to bold |
| `orbitron` | science fiction | normal to bold |
| `pixelify` | an old computer game | normal to bold |

- The first four come from the phone, so they look a little different on each phone. The others are in the app and look
  the same everywhere. A theme cannot bring a font file of its own.
- A weight that a font does not have becomes the nearest one it has.
- Letters that a font does not have, such as Greek in `figtree` or emoji in all of them, come from the phone's font.
- Handwritten and narrow fonts look smaller. Try a larger `font.labelSp` with them, and check long app names.
- An older version of the app shows a name it does not know as `sans`.

### Layout

| Field | Allowed | Default | What it changes |
|---|---|---|---|
| `clock.style` | `large` | `large` | There is only one clock style so far. Any other name shows as `large`. |
| `icons` | `none`, `mono`, `original` | `none` | App icons beside the names: none, gray, or in their own colors. |
| `alignment` | `start`, `center`, `end` | `start` | Which side the clock, date, names and search field sit on. `start` is the left in left-to-right languages. |
| `spacing.edgeDp` | number, 0 or more | `24` | The space at the sides of the screen (never less than 24) and under the date. |
| `spacing.rowDp` | number, 0 or more | `12` | The space between two rows, between an icon and its name, and beside the apps of an open folder. |

Widgets keep their own colors and fonts.

## Rules to know

- A field you leave out, or set to `null`, takes the default above.
- **A misspelled field name is silently ignored.** `"dimtext"` does nothing and you get the default `dimText`. If a
  change does not show, check the spelling first.
- A wrong value refuses the whole file, for example `"text": "white"` or `"weight": "heavy"`. So do a text where a
  number belongs (`"labelSp": "20"`), a file that is not valid JSON, and a file over 64 KB.

## Add a theme to the app

Every theme in the `themes/` folder of this repo is built into the APK.

1. Save your file as `themes/<id>.json`, for example `themes/my-theme.json`. The name must end in `.json`.
2. Commit and push it.
3. When it is on main and the **android** run there is green, the new version is out:
   [install](../README.md#install) or [update](../README.md#update) Minimal.
4. On the phone, long-press an empty place on the home screen, tap **Themes**, then tap your theme.

The build loads every theme in `themes/` the same way the phone does. It fails, naming the file and the reason, when
a file is refused or two files have the same `id`. It does not notice a misspelled field name. Both the app and the build
ignore files that do not end in `.json` (in small letters) and files in subfolders.

## Add a theme on the phone

1. Copy the `.json` file to the phone.
2. Long-press an empty place on the home screen, tap **Themes**, then **Import theme**, and pick the file.
3. Tap the theme to use it.

A file with a mistake is not imported and the app says what is wrong. If a theme with that `id` is already there, the
app asks before replacing it. **Delete** removes an imported theme; a built-in one with the same `id` then shows again.

## Which theme wins

When two themes have the same `id`, one imported on the phone wins over one from `themes/`, which wins over the
built-in `minimal`.

**Font**, **Font size**, **Text color** and **Alignment** in the launcher's settings go on top of every theme. Font
replaces `font.family`, Font size scales all four `sp` fields and Text color replaces `colors.text`. The letters of an
ASCII backdrop are a drawing: they keep their own font and size. Choose **Theme default** to see your theme's own values.

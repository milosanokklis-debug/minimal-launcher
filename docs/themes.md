# Writing a theme

A theme is one `.json` file of at most 64 KB. It sets the colors, fonts and spacing of the launcher.

- [Make a plain theme, step by step](#make-a-plain-theme-step-by-step)
- [Make a theme with ASCII art, step by step](#make-a-theme-with-ascii-art-step-by-step)
- [Check it on every screen](#check-it-on-every-screen)
- [The fields](#the-fields), [the fonts](#font-names) and [the rules](#rules-to-know)

## Make a plain theme, step by step

You need a text editor. To see the theme on every screen size before it is on a phone, you also need this repo, JDK 17
and the Android SDK.

1. Copy the [starter](#starter) into `themes/<id>.json`, for example `themes/dusk.json`, and change `id` to the same
   word and `name` to what the list shall show.
2. Pick `colors.background` first, then `colors.text` and `colors.accent` with a contrast of at least 4.5:1 to it, and
   `colors.dimText` with at least 3:1. Very light on very dark, or the other way round, is always safe.
3. Pick a [font](#font-names) and its sizes. Keep `labelSp` between 16 and 24: people also make all text up to twice as
   large in the settings of the phone.
4. [Check it on every screen](#check-it-on-every-screen).
5. [Add it to the app](#add-a-theme-to-the-app), or [to one phone](#add-a-theme-on-the-phone) without building anything.

## Make a theme with ASCII art, step by step

The drawing is part of the app, so this needs the repo and a change of its code: an art file, one line of Kotlin, one
word in the schema and the theme file. The example is a drawing named `forest`.

### 1. Find art you may use

The repo and the app are public. Use only your own art, or art whose own page says CC0, public domain or CC BY. Not
"non-commercial", not "no derivatives", and nothing without a stated licence. In finished ASCII art, keep the artist's
initials. Write source, maker, licence and what you changed into [CREDITS.md](../CREDITS.md#pictures). For your own art,
one sentence there is enough.

### 2. Make the letters

A picture with one clear subject on a dark, even background works best. Cut the subject out first, then:

```
pip install pillow
python3 scripts/picture_to_ascii.py tree.png 60 > tree.txt
```

Dark gray nearly disappears, so make every part you want to see at least half as bright as white. `60` is how many
letters wide it gets; add `--invert` for a dark subject on a light background. Open the result in an
editor with a font of equal letter widths, and delete loose letters around the subject.

### 3. Put it in the art file

Save all pieces in one file, `app/src/main/assets/art/forest.txt`, with a line of three dashes between two pieces:

```
   /\
  /  \
 /____\
   ||
---
  ^
 / \
/___\
  |
---
 ,
\|/
---
,|,
---
 .
.:.
```

- Give 5 to 10 pieces of different sizes. The first is the main one: it is at the right, a third of the way down. The
  app puts the others wherever there is room, some of them half over an edge, and fills the rest with small dots. So one
  file fits every screen, and you never draw a whole screen.
- Give at least four pieces besides the main one, one of them at most 8 letters wide and 2 lines high. Without a small
  one, gaps stay empty.
- Keep the main piece to about 25 lines, or put what matters in its upper part: a phone in landscape shows only about 27
  lines of it. On a small phone, app names cover parts of it, so do not let the subject depend on one small detail.
- Only plain ASCII: the letters from space to `~`. No tabs, no box characters, no emoji.
- At most 69 letters wide, which is as wide as a phone of 320 dp. A letter has a place of 4.6 by 8.4 dp.
- Letters look brighter the more ink they have, and the app colors them so: `` .'`,:;~-_ `` have `colors.divider`,
  `"=+*\/|()<>^` are between it and `colors.dimText`, `oxsvc` have `colors.dimText`, and all others `colors.text`.

### 4. Tell the app about it

1. Add one line to `ThemeBackdrop` in `app/src/main/java/dev/milo/minimal/theme/MinimalTheme.kt`, after the last entry
   and before the `}`. The first name is the
   one in theme files, the last that of the art file:

   ```kotlin
   @SerialName("forest") FOREST("forest"),
   ```

2. Add `"forest"` to the `enum` of `backdrop` in `docs/theme-schema.json`, and to `backdrop` in the table under
   [Colors](#colors).
3. Make `themes/forest.json` as in [the plain theme](#make-a-plain-theme-step-by-step) and add `"backdrop": "forest"`.
   Give `divider` a color between background and `dimText`: it paints the faint parts of the drawing.

### 5. What to avoid

- **Do not count on letters of equal width.** On some phones the font named "monospace" has a narrow space. An older
  drawing of this app painted whole lines of text and was squeezed to the left there. `drawAscii` puts every letter in
  the middle of a place of its own. Never draw a line of art with one `drawText`.
- Do not count on a screen size. Never make a drawing for one phone, and never place anything by a fixed number of
  letters from the left or the top.
- Do not make the drawing louder than the text. Few letters of the brightest group are enough.
- Do not leave room for text yourself. The app leaves out every letter that comes near a text, so it stays readable.

## Check it on every screen

```
./gradlew testDebugUnitTest --tests '*Theme*' --tests '*AsciiArt*'
```

`JAVA_HOME` has to name JDK 17 and `ANDROID_HOME` the Android SDK. The tests find your files by themselves; there is
nothing to add to them. Besides some tests of the code, the command runs these:

| Test | What it checks |
|---|---|
| `ThemeFolderTest`, `ThemeFilesTest` | The files are valid and agree with the schema, and no `id` is there twice. |
| `ThemePagesTest` | The contrast of the colors. Home and the app list fit nine screens: phones of 320 to 411 dp upright, in landscape and in split screen, a foldable and a tablet, some of them with font scale 0.85 or 2. |
| `AsciiArtTest` | Only for drawings: letters reach all four sides of 20 screen sizes from 320 x 480 to 1280 x 800 dp and of five densities, nothing moves with a font of unequal letters, and all pieces are ASCII and narrow enough. |

The names of failed tests, with the reasons, are in `app/build/reports/tests/testDebugUnitTest/index.html`. A reason
like `620 x 218 dp: {left=4, right=6, top=3, bottom=4}` means: each side is cut into 10 parts, and at least 4 of them must
have letters. Here the top has only 3. Add one more small piece and run the tests again.

Then **look at the pictures** of `ThemePagesTest` in `app/build/theme-pictures`. Their names say what they show, such as
`dusk-w360dp-h640dp-xhdpi-font-2.0-home.png`, and there is an `app-list` for each `home`. No test sees whether a theme is
pretty:

- Can you read the clock, the date and every app name at a glance, also at font scale 2?
- Does the drawing fill the left, the right, the top and the bottom?
- Do you recognise the subject on the small phone?

To try it by hand, start an emulator or connect a phone, install the app with `./gradlew installDebug`, pick the theme
and change the screen. Look at home, all apps, Settings and Themes each time:

```
adb shell wm size 720x1280            # small phone
adb shell wm density 320
adb shell settings put system font_scale 2.0
adb shell wm size 1080x2640           # tall phone, density 420
adb shell wm size 1812x2176           # unfolded foldable, density 420
adb shell wm size 1600x2560           # tablet, density 320
adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0
```

The emulator image `google_apis` is a good one to use. On GitHub, **Actions > emulator > Run workflow** tries the
built-in themes on the same sizes on Android 8.0 and 15.

## Starter

Copy this into a file, change `id` and `name`, then change what you like. These are the values of the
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
**Wallpaper** and **Jellyfish** use it:

- `wallpaper` shows the phone's bare wallpaper. The texts only have a soft shadow, black or white, whichever suits the
  text. Where Android tells the wallpaper's main color (Android 8.1 or newer), a light wallpaper gives dark text and a
  dark one light text, also when you change it. Otherwise the text has `colors.text`. On a wallpaper that is light in one
  place and dark in the next, no color is readable everywhere: choose a calm wallpaper, or a **Text color** that suits
  it. `colors.background` is not used.
- `aquatic` paints `colors.background` with jellyfish in ASCII letters on it, from faint to bright in `colors.divider`,
  `colors.dimText` and `colors.text`. Around every text and behind widgets, the letters of the drawing are left out, so
  that its contrast is at least 4.5:1. In Settings, Themes and the widget list the drawing is fainter. The name is older
  than the drawing.

`colors.dimText` and `colors.accent` are made lighter or darker where they would be hard to read. The **Text color** you
choose in the settings stays as it is; the shadows follow it. Where it is hard to read on the color of the drawing's
background, the room around the text turns black or white. Over the bare wallpaper it also colors the buttons, and it is
kept apart from the color for the other themes, so black text for a light wallpaper does not make a black theme
unreadable. Settings shows it below the theme in the list too. Widgets keep their own colors.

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

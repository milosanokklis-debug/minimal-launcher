# Minimal

A minimalist Android launcher (home app). The home screen is a clock, the date, and your favorite apps and folders as text
over the phone's wallpaper; swipe left anywhere for all apps, right for the camera or another app you choose. Swipes down and
up can open apps too.
It uses the network only for updates. Android 8.0 (API 26) or newer.

## Install

1. On the phone, open
   <https://github.com/milosanokklis-debug/minimal-launcher/releases/latest/download/minimal.apk>. It always downloads
   the newest version; you need no GitHub account.
2. Open the downloaded file. When Android asks, allow your browser or file manager to install unknown apps.
3. Tap **Install**, then **Open**. Later you find **Minimal** in your phone's app list, like any other app.
4. On Minimal's screen, tap **Make Minimal your home app** and pick **Minimal**.

**Coming from a debug build** (`app-debug.apk`), you have to uninstall it once, because the signing key has changed:

1. In Minimal, **Settings > Export backup**.
2. Uninstall Minimal, then install it with the steps above.
3. **Settings > Restore backup**. Widgets do not come back with it: add them again.

After that, updates install over the top and keep your settings.

## Update

Long-press an empty place on the home screen, then **Settings**. At the end of the list, under **Updates**:

1. Tap **Update Minimal**. It finds the newest version, downloads and checks it, and opens Android's installer. You see
   the version and the progress, and **Cancel** stops it. If you have the newest version, it says so and downloads
   nothing.
2. The first time, tap **Open Android settings** and allow Minimal to install apps, then go back. The update goes on
   from there.
3. Confirm in Android's installer.

Minimal only opens the installer for a newer version that is signed with its own key. It also looks for a new version at
most once a day, when you open Settings, and shows a line there when there is one; that check never downloads anything.
**Check once a day** turns it off. The network is used only for updates, and only GitHub is asked.

## Set it as the home app

Open **Minimal** from your phone's app list, tap **Make Minimal your home app**, then pick **Minimal**. Some older phones
show a list of default apps first: tap **Home app** there. The line is only there while another app is the home app; until
you switch, back and Home take you back to that one.

To switch back, pick your previous launcher in Android's **Settings > Apps > Default apps > Home app**. Names differ a
little between phones.

## Find an app

Swipe left anywhere on the home screen: the list comes in from the right. Swipe right, or use back or Home, to close
it. With gesture navigation, start away from the very edge of the screen: Android uses most of it for its own back
gesture. A widget that scrolls sideways keeps the swipes on it.

Scroll, or slide a finger along the letters at the right; it does not have to stay on them. A faint letter has no apps
and takes you to the nearest one that has. Or type in the search; Enter opens the app when only one is left.

Long-press an app to rename it, hide it, open its info or uninstall it. The same menu adds it to the home
screen: as a favorite or in a folder.

## Open an app with a swipe

Swipe right anywhere on the home screen. It opens the phone's camera app, or the app you choose under **Settings > Swipe
right opens**. If that app is no longer installed, or the phone has no camera app, a short message says so.

**Swipe down opens** and **Swipe up opens** in the same place choose an app for those swipes. Until you do, a swipe down
opens the notifications and a swipe up does nothing; the first entry of the list goes back to that. A swipe down that starts
in the top quarter of the screen always opens the notifications. When the home screen is longer than the screen, a swipe
scrolls it first: swipe again at its end to open the app.

## The home screen

- Tap the clock for your alarms, the date for your calendar, a folder to open or close it.
- Long-press an empty place for the menu: add widget, new folder, edit home, themes, settings.
- **Add widget** lists the phone's widgets by app; the one you tap goes to the end of the column. Android may ask you to
  allow it first, and some widgets open their own setup.
- A widget handles its own touches: long-press beside it for the menu.
- Long-press a folder to rename it, choose its apps or delete it; long-press an app for its menu.
- **Edit home** shows a handle to drag each row and a cross to remove it. Minus and plus make a widget
  shorter or taller. **Done**, back or Home ends it.
- Swipe down for the notifications: from anywhere, or only from the top quarter of the screen once an app is chosen for that
  swipe. Some phones block this for home apps.

An uninstalled app disappears from the home screen by itself. A hidden one comes back when it is shown again.

## Settings

Long-press an empty place on the home screen, then **Settings**:

- **Swipe right opens**, **Swipe down opens** and **Swipe up opens** name the apps for those swipes on the home screen:
  **Camera**, **Notifications** and **Nothing** until you choose others.
- **Background**: **Phone wallpaper**, the default, shows your wallpaper behind the home screen and all apps, darkened or
  lightened just enough to read the text. **Theme colour** paints the theme's background instead. The themes
  **Wallpaper** and **Jellyfish** bring their own background, so there this setting does nothing.
- **Font** lists the phone's own fonts and twelve that come with the app, each in its own letters. Letters that a font
  does not have come from the phone's font.
- Font, font size and text color go on top of any theme. **Theme default** brings the theme's own back.
- **Hidden apps** lists what you hid; **Unhide** shows an app again.
- **Export backup** saves your settings, home screen and imported themes as one JSON file, where you choose.
- **Restore backup** replaces your settings and home screen with those of such a file and adds its themes. It asks
  first, and a file it cannot use changes nothing. Android ties a widget to one installation, so after a reinstall
  or on another phone the widgets are left out: add them again.

## Themes

Long-press an empty place on the home screen, then **Themes**. Each theme shows a preview; tap one to use it.
**Import theme** adds a `.json` theme file of at most 64 KB from the phone and says what is wrong with a file it
refuses. A theme with the same id is only replaced after you agree. **Delete** removes an imported theme.

Built in are Minimal, Ink, Paper and two that go behind every page, settings included:

- **Wallpaper** shows the phone's wallpaper with nothing but text on it. The text is light or dark to suit the
  wallpaper, or has the **Text color** you choose right below the theme in the list. That color is only for this theme:
  the other themes keep theirs.
- **Jellyfish** is a blue sea full of jellyfish, drawn in ASCII letters after pictures that their makers gave away:
  see [the credits](CREDITS.md#pictures). It fills screens of every size.

The look comes from JSON theme files: [how to write one](docs/themes.md). `docs/theme-schema.json` is the exact
format. Themes imported on the phone (`files/themes/`) win over those in the APK (`assets/themes/`, from
`themes/` here), which win over the built-in `minimal`. Fields a file leaves out come from `minimal`; a file with a
mistake is skipped.

To use a theme's look in Victoria Launcher, tap **Make Victoria file** in the same list: [how to](docs/victoria.md).

## Credits

[CREDITS.md](CREDITS.md) lists the fonts in the app with their authors and licences. The licence texts are in the app
too, under **Settings > Licences**.

## Build

Gradle with JDK 17: `./gradlew assembleDebug testDebugUnitTest lintDebug`.
`./gradlew :app:assembleRelease -PversionCode=<number>` makes a signed APK. It needs these environment variables, and fails
without them: `RELEASE_KEYSTORE_FILE` (path of the keystore), `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and
`RELEASE_KEY_PASSWORD`. Each merge to main that passes the **android** workflow is published as a GitHub release, signed
with the key in the repository's Actions secrets (`RELEASE_KEYSTORE_BASE64` instead of the path).

`themes/*.json` files are copied into the APK under `assets/themes/`.

## Test on an emulator

The **emulator** workflow installs the debug APK on Android 8.0 and 15 emulators, makes it the home app and tries the
main features. It also sets wallpapers of its own, made by the small `wallpapers` app, to try the Wallpaper theme, and
updates a release APK from inside the app to a higher version, with throwaway keys and a local server.
Another job opens Minimal by its icon in the phone's own launcher and makes it the home app from there.
Further jobs try the swipe to the right, those down and up with the Settings page, every font, and the main pages on small,
tall, wide, folding and tablet screens, upright and in landscape, with small and large system fonts. **light** in **Run workflow**, or the words "Lighter emulator
tests" in the description of a pull request, leave most of these out: only the main features, the swipes down and
up, small phones and the update are tried.
It runs on pull requests that change these tests or the update code. To start it by hand: **Actions > emulator > Run
workflow**, and pick a branch whose newest **android** run is green.

The result tables are in the summary of the run. The screenshots and logs are under **Artifacts**, in
**emulator-report-api-26** and **-35**, and the same for **icon-report**, **swipe-report**, **gestures-…-report**, **fonts-report**, **screens-…-report** and **update-report**.

The **published-update** workflow tries a real update: it installs an older release from its public link, changes the
theme and a setting, and updates to the newest release with the button in Settings, on both Android versions. Start it
by hand after a release, with the tag of the older one, such as `v0.1.288`.

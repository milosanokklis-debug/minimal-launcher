# Minimal

A minimalist Android launcher (home app). For now the home screen is a clock.
It has no internet permission. Android 8.0 (API 26) or newer.

## Download the APK

1. On GitHub, open **Actions**, then the newest green **android** run of the branch you want.
2. Under **Artifacts**, download **app-debug**.
3. Unzip it. Inside is `app-debug.apk`.

## Install

1. Copy `app-debug.apk` to the phone (or download it there) and open it.
2. When Android asks, allow your file manager or browser to install unknown apps.

If Android refuses to update an installed copy, the signing key has changed: uninstall Minimal first, then install
the new APK.

## Set it as the home app

**Settings > Apps > Default apps > Home app**, then pick **Minimal**. To switch back, pick your previous launcher
on the same screen. Names differ a little between phones.

## Themes

The look comes from JSON theme files. See `docs/theme-schema.json` for the allowed fields and `themes/minimal.json`
for a complete example. Themes imported on the phone (`files/themes/`) win over those in the APK (`assets/themes/`, from
`themes/` here), which win over the built-in `minimal`. Fields a file leaves out come from `minimal`; a file with a
mistake is skipped.

## Build

Gradle with JDK 17: `./gradlew assembleDebug testDebugUnitTest lintDebug`.
`themes/*.json` files are copied into the APK under `assets/themes/`.

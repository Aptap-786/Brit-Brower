# Orbit Browser

Orbit is a native Android browser for ARM64 phones running Android 10 or later. Its start screen provides search, a new tab, browser shortcuts, and entry points to Chromium's extension manager and the Chrome Web Store. Orbit's launcher artwork is generated, and its controls use original SVG artwork.

## Extensions

Open **Web Store** on the start screen, find an extension, and turn on **Desktop site** from Chromium's three-dot menu if the store hides **Add to Chrome**. Review the extension's requested permissions before installing. Installed add-ons appear in the browser's three-dot menu and in **Manage** on the Orbit start screen. Orbit uses Gemnium's Chromium extension interface for mobile screens. Compatibility depends on the extension and its APIs. Manifest V3 is the intended baseline.

The 1.0 APK is signed for sideloading. It keeps the pinned upstream package ID, `com.gemnium.browser`, for compatibility with Chromium's native components. A phone with upstream Gemnium installed cannot install Orbit alongside it. Orbit uses its own signing key. Keep the signing key for future Orbit APK updates.

## Build

Open this directory in Android Studio to edit the native start screen. The Android Studio `app` module previews that UI. To produce the integrated browser, run [tools/build.sh](tools/build.sh). The integration uses a pinned ARM64 build from [Gemnium v159.0.8154.58-r1](https://github.com/NicoleXeon/Gemnium/releases/tag/v159.0.8154.58-r1) and retains its engine, browser chrome, extension runtime, and default-browser intent filters. The packaging step adds the Orbit activity, label, artwork, and credits.

The build script requires Android SDK Platform 35 and Build Tools 35.0.0, Java 17 or later, Eclipse ECJ 3.42.0, Python 3 with Pillow, and curl. Set `ANDROID_HOME`, `ORBIT_ECJ_JAR`, `ORBIT_BUILD_DIR`, `ORBIT_KEYSTORE`, and `ORBIT_PASSWORD_FILE`. Use the keystore alias `orbit` and use the store password for the key. By default, the signed APK is placed under `build/`. Run `python tools/render_icons.py` with CairoSVG and Pillow installed after editing the SVGs or icon artwork.

The upstream notices are included in [licenses](licenses) and in the APK. Chromium's third-party credits are available under **About Orbit → Licenses**.

# TextPocket 1.0

Native offline Android text editor and file exporter. Android 8 (API 26) or newer. No permissions, no network, no analytics, no WebView, no external runtime dependencies.

- Native editable text area; standard Android paste or explicit paste button (replaces selection).
- Up to 1,000,000 UTF-16 code units; larger insertions are rejected rather than silently truncated. Actual clipboard size depends on Android.
- TXT, Markdown (source preserved exactly, not rendered), JSON object, strict JSON pretty print (preserves number spelling and duplicate keys), JSONL (one text object per line), HTML (escaped plain text), CSV (one column, formula-prefix neutralization), Base64 UTF-8, arbitrary extension (unmodified text).
- Preview capped at 20,000 characters; save uses full output. Clipboard output capped at 200,000 characters to avoid large IPC transactions.
- Conversion, autosave and file writing happen on one background executor. Local autosave with AtomicFile; leaving the app may delay writes until the executor completes.
- Android system document picker sets the actual save location. No broad storage permission needed.

## Build
Requires JDK 21, official Android SDK platform 35 and build-tools 35, zip, Bash.
Set ANDROID_PLATFORM and ANDROID_BUILD_TOOLS to their actual directories.
Generate a private keystore for the release (do not commit it):
    keytool -genkeypair -storetype PKCS12 -keystore textpocket.p12 -alias textpocket -keyalg RSA -keysize 3072 -validity 10000
Set TEXTPOCKET_KEYSTORE, TEXTPOCKET_STOREPASS, TEXTPOCKET_KEYPASS and run ./build.sh.
For upgrades use the original signing key and increment versionCode.

Tests: 52 JVM checks including exact TXT/MD preservation, strict JSON parsing, malformed/deep JSON rejection, 10k/100k/1M UTF-16 code unit conversion under a 128 MiB Java heap. APK built with official AAPT2/D8 and verified by apksigner and zipalign; manifest requests zero permissions. No physical device or emulator available: Android UI insertion, performance and save-picker behavior still need on-device verification.

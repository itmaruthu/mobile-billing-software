# Grocery billing app (Android)

The owner speaks an order in Tamil, checks the slip and makes the bill. Works offline on Android 8 and later.

| Part | What it holds |
|---|---|
| `core/` | Order parser, slip, prices, payments, printer commands. Plain Kotlin, no Android. |
| `native/` | Rust layer over [TinyASR](https://github.com/dkaraush/tinyasr), pinned to one commit |
| `app/` | Screens, database, microphone, scanner, printing |

## Build

Needs JDK 21, the Android SDK (platform 36, NDK 28.2.13676358) and Rust:

```
rustup target add aarch64-linux-android thumbv7neon-linux-androideabi
export ANDROID_HOME=/path/to/sdk
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew -Pemulator :app:assembleDebug  # x86_64 emulator; also: rustup target add x86_64-linux-android
./gradlew :core:test :app:testDebugUnitTest
```

The first build downloads the 38 MB Tamil model and checks it. The app tests save a picture of every screen in `app/build/screens`.

`TinyAsrTest` runs the real engine on real recordings and is skipped unless you build `native/` for your computer and set `SPEECH_TEST_DIR` (see the test).

## Before shop owners use it

- **Sign-in SMS.** The test build sends no SMS and accepts `123456`. The release build lets nobody in until an SMS service is connected in `app/src/release/.../OtpService.kt`.
- **Release key.** Release builds are unsigned. `debug.keystore` is public and signs test builds only.
- **Backup.** Relies on the phone's own Google backup. There is no backup button yet.
- **Privacy.** Speech never leaves the phone. Google's barcode reader sends Google anonymous usage figures; say so in the privacy policy.
- **Try on real phones:** hearing in a noisy shop, speed on a cheap phone, a real 58 mm printer, scanning, WhatsApp.

## Rules the code keeps

- A row it is unsure of is yellow, counts as ₹0 and blocks the bill.
- No price spoken: the saved price is used. A spoken price is for that bill only, unless the item had none.
- Bills are never edited, only cancelled; numbers have no gaps.
- Money is whole paise, quantities are thousandths.

## Item names

- `core/src/main/resources/starter-items.txt`: 650 names a shop starts with, used for speech and search. Add new ones **at the end only**: an update gives existing shops the rows after the last one they had.
- `core/src/main/resources/products.tsv`: about 32,000 packets with barcodes, from Open Food Facts and its sister projects (Open Database License, credited in the app). Rebuild with `tools/products.py`. Used for scanning and typed search, not for speech. Volunteers typed the names, so the owner always checks one before it is saved. It has no prices.

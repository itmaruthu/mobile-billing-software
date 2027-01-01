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

- **Sign-in SMS.** Firebase phone sign-in sends the code (`FirebaseOtp.kt`). Put `google-services.json` in `app/`; it is not kept in git. Without it the test build sends nothing and accepts `123456`, and the release build lets nobody in. In Firebase:
  1. Use a project of its own, on the same billing account as your other apps, so that shop owners and another app's users do not mix. Phone SMS needs the Blaze plan.
  2. Add two Android apps, `com.vaaikanakku.grocery` and `com.vaaikanakku.grocery.test`, each with the SHA-1 and SHA-256 of the key that signs it (`./gradlew :app:signingReport`; for Play, the key shown in Play Console).
  3. Turn on Authentication, Phone. Allow SMS to India only, add a test number with a fixed code, and set a budget alert.
  4. Turn on the Play Integrity API in the same Google Cloud project, then download `google-services.json`, which covers both apps.
- **Release key.** Release builds are unsigned. `debug.keystore` is public and signs test builds only.
- **Backup.** The owner saves a file locked with a password (`Backup.kt`, `Sealed.kt`); the app opens it again to check it. A forgotten password cannot be reset. Android's own Google backup is also on.
- **Privacy.** Speech never leaves the phone. Google's barcode reader sends Google anonymous usage figures, and Firebase receives the owner's mobile number to send the OTP; say so in the privacy policy.
- **Try on real phones:** hearing in a noisy shop, speed on a cheap phone, a real 58 mm printer, scanning, WhatsApp.

## Rules the code keeps

- A row it is unsure of is yellow, counts as ₹0 and blocks the bill.
- No price spoken: the saved price is used. A spoken price is for that bill only, unless the item had none.
- Bills are never edited, only cancelled; numbers have no gaps.
- A packet is billed to the paisa and never above its MRP without a yellow question. Weighed goods come to whole rupees.
- Barcodes are compared through `barcodeKey`. One barcode has one item, and moves only after the owner removes it from the old one.
- What a packet is (`product`) is kept apart from the shop's own price, MRP and GST (`item`), so that product facts can be shared later without prices.
- Every price, MRP, name and barcode change is noted in `change`.
- Discounts: a row's own comes first, then the one kept on the item, then the one kept on the shop; they are never added together. A price said for this bill is not cut by a kept discount. Rupees off come after any percentage and always add up to exactly what was typed.
- `bill_line.rate` and `amount` are what was paid; `actualRate` and `actualAmount` are the MRP or usual price at that moment. Both are empty on bills from before version 0.5.
- One phone holds one shop's book. Only its owner's number opens it.
- Money is whole paise, quantities are thousandths.

## Item names

- `core/src/main/resources/starter-items.txt`: 650 names a shop starts with, used for speech and search. Add new ones **at the end only**: an update gives existing shops the rows after the last one they had.
- `core/src/main/resources/products.tsv`: about 32,000 packets with barcodes, with brand and often a size, from Open Food Facts and its sister projects (Open Database License, credited in the app). Rebuild with `tools/products.py`. Used for scanning and typed search, not for speech. Volunteers typed the names, so the owner always checks one before it is saved. It has no prices.

## Changing the database

Raise `ShopDb.VERSION`, add the migration, build once and commit the new file in `app/schemas`. `SafeTest` opens a version 1 book with the new app; add the same check for each version shops have used. A backup from an older app takes the same path.

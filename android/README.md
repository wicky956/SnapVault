# SnapVault for Android

Native Kotlin version of SnapVault, for Android 10 and newer. It sorts screenshots, reads the text in them on the phone, and turns them into calendar events, map searches, reminders, receipts and lists. The website in the parent folder is the prototype.

- `core`: rules with no Android code (kind of screenshot, dates, amounts, addresses, hiding of private numbers, search words, limits, weekly summary).
- `app`: Room database, screenshot import, ML Kit text reading, background work, notifications and the Compose screens.

## Build and test

Open this folder in Android Studio, or run:

    ./gradlew :core:test :app:testDebugUnitTest
    ./gradlew :app:assembleDebug

## Test build

`assembleDebug` makes a build in which every feature works without any account:

- While `snapvault.testServerUrl` is empty, simple rules on the phone (`PretendAi`) stand in for the AI. With an address, the build uses the test server.
- Purchases are pretend and cost nothing. They show the planned prices.
- Ads are Google's test ads.
- Settings ends with test tools: add eight sample screenshots, Pro on or off, go to the next day, show today's notifications, and reset the limits.

This code is only in `app/src/debug`. The release build cannot contain it.

## Settings

All of them are in `gradle.properties`, with an explanation next to each: the server address, the Google Cloud project number and the AdMob ids. None of them is a secret. This repository is public, so keep the test server's address out of it and pass it as `-Psnapvault.testServerUrl=<address>`.

## What leaves the phone

Pictures never do. If the person leaves "AI details" on, the text of a screenshot goes to the server and to OpenAI, after `Privacy.kt` has removed card numbers, passwords and one-time codes. Android's backup is off because the texts are private. Settings has an export instead.

## Release

Do the steps in `../server/README.md` first. Then:

1. Create the app `app.snapvault` in Play Console.
2. Create a subscription with the id `snapvault_pro` and two base plans that renew: `yearly` ($29.99) and `monthly` ($4.99). For the free trial, add an offer with a free phase of 7 days. The app shows the prices and trials that Google Play returns.
3. In AdMob, create the app, one native ad unit and one rewarded ad unit, and a consent message under Privacy & messaging. Put the three ids in `gradle.properties`.
4. Create an upload key: `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000`. Then create `keystore.properties` in this folder with `storeFile=upload.jks`, `storePassword`, `keyAlias=upload` and `keyPassword`. Git ignores both files. Keep a copy of them somewhere safe.
5. Raise `versionCode` in `app/build.gradle.kts`, run `./gradlew :app:bundleRelease` and upload `app/build/outputs/bundle/release/app-release.aab` to the internal testing track. Real purchases and the Play Integrity check work only in a build from Google Play. License testers in Play Console pay nothing.
6. Fill in the declaration for photo and video permissions. Google allows `READ_MEDIA_IMAGES` only when broad access is the core purpose of the app. Say that SnapVault finds and sorts new screenshots by itself, and add a short video of it. Google can refuse. The app then still works with chosen pictures and with sharing, but new screenshots are not found by themselves.
7. Fill in the other forms: the privacy policy address (`snapvault.serverUrl` followed by `/privacy`), the target audience, ads, and data safety. For data safety: the app sends screenshot text to the server and to the AI company, a device id for the limits, purchase data, and what the AdMob SDK collects.

The Bricolage Grotesque font (`app/src/main/assets/licenses/bricolage.txt`, OFL) and the Material Symbols icons (Apache 2.0) are free to use in the app.

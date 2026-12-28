# Rotation

Android app that opens a list of apps and websites one by one. Press Next (notification,
floating button or Quick Settings tile) to move to the next item.

- `app/` – the app (native Android framework widgets, no libraries)
- `docs/` – the link page served at https://rotation.pcoffline.dev, which opens shared rotations
  in the app, plus `.well-known/assetlinks.json` for verified app links

## Build

`app/build.sh` builds without Gradle. It needs JDK 17+, the Ubuntu packages
`android-sdk-build-tools`, `android-sdk-platform-23` and `dalvik-exchange`, and Robolectric's
`android-all` 14 jar from Maven Central (path in `API_JAR`). `app/stubs/` holds compile-only
`java.util.function` stubs that jar lacks; they aren't packaged.

`app/build.gradle.kts` is an untested Gradle setup for Android Studio.

## Signing

The keystore and its passwords are not in this repo. Copy `app/keystore.properties.example` to
`app/keystore.properties`, point `storeFile` at the keystore and fill in the passwords. Updates
only install over earlier versions when signed with the same keystore, and
`docs/.well-known/assetlinks.json` lists that key's SHA-256 fingerprint.

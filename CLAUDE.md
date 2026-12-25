# XpiderMetal

## Version

Raise the version before every build, in `defaultConfig` of `app/build.gradle.kts`:

- `versionCode`: add 1.
- `versionName`: add 1 to the last number (`0.4.0` → `0.4.1`). Change the first two only when the user asks.

Every Gradle run that compiles the app counts as a build (`assemble…`, `bundle…`, `install…`, tests), also one
that is repeated after fixing an error. One run with several tasks is a single build, so it raises the version once.

This does it:

```bash
perl -i -pe 's/(versionCode = )(\d+)/$1.($2+1)/e; s/(versionName = "\d+\.\d+\.)(\d+)/$1.($2+1)/e' app/build.gradle.kts
```

## Crear release

When the user says "Crear release", do all of this. If you think that a release is worth making and they have not asked
for it, ask first and wait for the answer.

1. Raise the version, then run the unit tests and build with `./gradlew :app:testDebugUnitTest :app:assembleRelease`.
   It needs `ANDROID_HOME` and a JDK 21 in `JAVA_HOME`: Gradle 8.8 does not run with the Java 25 of Android Studio.
2. Align and sign `app-universal-release-unsigned.apk` with `zipalign` and `apksigner`. The key is in
   `~/.android/xpidermetal-release/`. Pass its password with `--ks-pass file:…`, never print it, and never commit either.
   The certificate must be the one of the previous release, or nobody will be able to update.
3. Install the signed APK in an emulator and check that it opens.
4. Commit, `git pull`, and push the current branch to `origin`. If the pull brings changes, begin again from 1.
5. Create the release on GitHub, not as a draft or prerelease, on the pushed commit. For Obtainium:
   - The tag is `v` and the `versionName`, such as `v0.4.70`, and the title is `XpiderMetal 0.4.70`.
   - It has a single APK, `XpiderMetal-<version>-universal.apk`, so that there is nothing to choose, and `SHA256SUMS.txt`.
   - The notes are in Spanish: what is new, how to install it with Obtainium, and the known limitations.

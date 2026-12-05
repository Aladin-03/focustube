# Releasing FocusTube

Every version is published as a GitHub Release with the signed APK attached. APKs, the keystore and
`keystore.properties` are never committed: `.gitignore` covers `*.apk`, `*.aab`, `*.jks`,
`*.keystore` and `keystore.properties`, and the pre-commit hook refuses secret files.

Ask Aladin before pushing a tag or publishing a release.

## Steps

1. **Bump the version** in `app/build.gradle.kts`: `appVersion = "X.Y.Z"`. `versionCode` follows
   from it (major x 10000 + minor x 100 + patch, so 1.0.0 = 10000, 1.2.3 = 10203). It must be higher
   than the last release, or phones won't install the update.
2. **Build the signed release** (needs `keystore.properties` and the keystore, see README.md):

   ```
   ./gradlew lintDebug testDebugUnitTest
   ./gradlew assembleRelease          # runs verifyReleaseHasNoKey afterwards
   ./gradlew verifyReleaseHasNoKey    # must print "0 keys"
   ```

3. **Check the signature** is the release key (`CN=FocusTube`), not the debug key:

   ```
   $ANDROID_HOME/build-tools/<version>/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   ```

4. **Commit the version bump** on `main` (after the branch is merged), then tag it:

   ```
   git tag -a vX.Y.Z -m "FocusTube X.Y.Z"
   git push origin main vX.Y.Z
   ```

5. **Publish the release** with the APK and short notes (what changed, for the people using it):

   ```
   cp app/build/outputs/apk/release/app-release.apk /tmp/FocusTube-X.Y.Z.apk
   gh release create vX.Y.Z /tmp/FocusTube-X.Y.Z.apk --title "FocusTube X.Y.Z" --notes-file notes.md
   ```

   Keep `notes.md` out of the repo (or delete it afterwards). Check the release page: one APK, no
   other files, nothing secret in the notes.

## Updating a phone

A new release installs over the old one and keeps all data, because both are signed with the same
key. Losing the keystore means updates can no longer install over the app.

## Moving data in or out of the release app

The release app isn't debuggable, so `adb run-as` can't reach its data. The `releaseMove` build is
the same app signed with the same key but debuggable. It is a local tool only: never share or
publish it.

1. `./gradlew assembleReleaseMove` (runs `verifyReleaseMoveHasNoKey`).
2. `adb install -r app/build/outputs/apk/releaseMove/app-releaseMove.apk` over the release app
   (same id and key: no uninstall, data kept).
3. Copy the data with `adb exec-out run-as dev.aladins.focustube ...`.
4. `adb install -r app/build/outputs/apk/release/app-release.apk` over it again, and delete the
   `releaseMove` APK.

The saved keys are encrypted with a key tied to that install. They survive an install over the app,
but not an uninstall or a copy to another install: there they are typed again.

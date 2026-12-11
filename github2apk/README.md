# Github2Apk — URL to Android APK

Build an installable Android APK from an HTTPS website using GitHub Actions.

## How it works

1. Create a GitHub repository from these files.
2. Open **Actions → Build WebView APK → Run workflow**.
3. Enter the website URL (must start with `https://`), then run the workflow.
4. When the run finishes, download **webview-apk** from the run's Artifacts section.
5. Extract the ZIP and install the APK on Android.

The app is a native Android application whose website content is rendered by Android System WebView. This is the practical native-WebView approach for turning arbitrary websites into APKs.

## Important signing note

- If repository secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEY_ALIAS`, `ANDROID_KEYSTORE_PASSWORD`, and `ANDROID_KEY_PASSWORD` are configured, the workflow uses that persistent signing key. This is the correct option for publishing updates to the same app.
- If those secrets are absent, the workflow creates a temporary signing key so the APK can be installed and tested. A later build will have a different signing identity and **cannot update** an APK signed by the previous temporary key. Back up and use a persistent keystore before distributing the app.
- Never commit a keystore or signing passwords to the repository.

## Configure persistent signing (recommended)

Create a release keystore securely on a trusted computer. Base64-encode the keystore file, then add these repository Actions secrets:

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64 contents of your `.jks` or `.keystore` file |
| `ANDROID_KEY_ALIAS` | Key alias |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_PASSWORD` | Key password |

Example base64 commands:
- Linux: `base64 -w 0 release.jks`
- macOS: `base64 < release.jks`
- PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks"))`

Keep the original keystore and passwords in a secure backup. Anyone with the signing key can publish updates as your app.

## Security behavior

- HTTPS-only website URL; cleartext HTTP is rejected.
- Android Network Security Config denies cleartext traffic.
- WebView Safe Browsing is enabled where supported.
- Mixed content is blocked.
- WebView file access and content access are disabled.
- SSL certificate errors are always cancelled; the app never bypasses TLS errors.
- External/non-HTTPS navigation is not loaded inside the app.
- JavaScript and DOM storage are enabled because many modern websites require them.
- Third-party cookies are disabled by default.
- The app does not request location, contacts, camera, microphone, SMS, or storage permissions.

A website can still present its own risks. Only build apps for websites you own or are authorized to package. This template is not a guarantee of Google Play policy compliance; apps that are merely website wrappers may be rejected or require additional functionality.

## Customization

- App name: `app/src/main/res/values/strings.xml`
- Package ID: `app/build.gradle` → `applicationId`
- App icon: replace files under `app/src/main/res/mipmap-*`
- Initial URL: provided at workflow run time; local builds default to `https://example.com`.

## Local build

Requires JDK 17 and Gradle 8.9. From the repository root:

```bash
gradle assembleRelease -PSTART_URL=https://example.com
```

For a local release build, configure signing in `app/build.gradle` or use Android Studio's signing workflow. GitHub Actions handles signing automatically as described above.

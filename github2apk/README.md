# Github2Apk — URL to Android APK

Build an installable Android APK from an HTTPS website using GitHub Actions. The Android application is native and uses Android System WebView to render the selected website.

## Dashboard

The static dashboard is in `docs/index.html`. It validates an HTTPS URL, copies it, opens the GitHub Actions workflow, and displays recent public build runs.

**Important:** GitHub does not allow an unauthenticated GitHub Pages page to start a workflow securely. For that reason, the dashboard does not contain a Personal Access Token. After it opens the workflow page, paste the copied URL into `website_url` and press **Run workflow**. Never put a GitHub token in the HTML or commit one to this repository.

### Enable GitHub Pages once

1. Open repository **Settings → Pages**.
2. Under **Build and deployment → Source**, select **GitHub Actions**.
3. Save, then open **Actions → Deploy Github2Apk Dashboard** and run the workflow (or push a change under `docs/`).
4. When deployment succeeds, the dashboard will be available at:

   `https://giatnoamd-code.github.io/rolinknet/`

## App identity and updates

Each build now accepts three identity inputs:

- `website_url`: HTTPS website to load.
- `app_name`: label displayed under the Android launcher icon (1–40 characters).
- `application_id`: unique Android package ID, for example `id.rolinknet.tokoku`.

Use a different `application_id` for each separate app. To update an existing app, keep both its `application_id` and its signing keystore unchanged. The workflow increments `versionCode` automatically on every run.

**Important for the first persistent-key migration:** APKs built before a persistent keystore is configured were signed with temporary keys. Android will reject an update signed with a different key. Uninstall that earlier test APK once, install the first APK signed with the permanent key, and future builds using that same key can update it normally. Uninstalling removes the app's local data.

## Build an APK

1. Open **Actions → Build WebView APK → Run workflow**.
2. Enter a complete HTTPS website URL, app display name, and application ID.
3. When the run finishes successfully, open the run and download the `webview-apk` artifact.
4. Extract the ZIP. It contains `webview-app.apk` and `SHA256SUMS.txt`.
5. Install the APK on Android.

The workflow validates the inputs, builds the release APK, increments the version code, signs it, and retains the artifact for 14 days. Configure the persistent signing secrets below before relying on in-place app updates.

## Persistent signing key — required for app updates

The workflow can use a persistent release keystore when all four repository Actions secrets below are configured:

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64 contents of your `.jks` or `.keystore` file |
| `ANDROID_KEY_ALIAS` | Key alias |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_PASSWORD` | Key password |

If these secrets are absent, the workflow creates a temporary key. This is suitable for testing only: a later temporary key will be different and Android will not accept that later APK as an update to the previously installed app. Configure and securely back up a permanent keystore before distributing the app. Never commit the keystore or passwords to Git.

## Security behavior

- HTTPS-only start URL; embedded URL credentials are rejected.
- Android Network Security Config denies cleartext traffic.
- WebView Safe Browsing is enabled where supported.
- Mixed content, file access, and content access are disabled.
- SSL certificate errors are cancelled; TLS errors are never bypassed.
- Non-HTTPS navigation is blocked.
- JavaScript and DOM storage are enabled for modern website compatibility.
- Third-party cookies are disabled by default.
- The app does not request location, contacts, camera, microphone, SMS, or storage permissions.

Only package websites you own or are authorized to use. A WebView wrapper is not automatically compliant with Google Play policies.

## Android project

The Android Gradle project is in `github2apk/`. It uses JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, compile SDK 35, min SDK 23, and target SDK 35.

For a local build from the repository root:

```bash
gradle --no-daemon -p github2apk assembleRelease -PSTART_URL=https://example.com
```

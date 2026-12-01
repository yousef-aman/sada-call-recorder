# Releasing Sada

Releases are built and published by `.github/workflows/release.yml` when a tag starting with `v` is pushed.

## One-time: add the signing secrets

The workflow needs four repository secrets (GitHub: Settings > Secrets and variables > Actions > New repository secret). Gradle's signing config reads them from the environment as `SADA_KEYSTORE_FILE`, `SADA_KEYSTORE_PASSWORD`, `SADA_KEY_ALIAS` and `SADA_KEY_PASSWORD`.

| Secret | Value |
| --- | --- |
| `SADA_KEYSTORE_BASE64` | The keystore file, base64-encoded (below) |
| `SADA_KEYSTORE_PASSWORD` | The keystore password |
| `SADA_KEY_ALIAS` | The key alias inside the keystore |
| `SADA_KEY_PASSWORD` | The key password |

Create a keystore if you do not have one. Keep it, and its passwords, safe: losing it means users cannot update the app.

```bash
# Generate a 4096-bit RSA key valid for ~27 years, stored in sada-release.jks
keytool -genkeypair -v -keystore sada-release.jks -alias sada -keyalg RSA -keysize 4096 -validity 10000
```

Encode it and copy the result into the `SADA_KEYSTORE_BASE64` secret:

```bash
# Encode the keystore as a single line of text (no line wraps) and copy it to the clipboard
base64 -w0 sada-release.jks | xclip -selection clipboard
```

- `base64 -w0` turns the binary file into text on one line (on macOS use `base64 -i sada-release.jks`).
- `xclip -selection clipboard` copies that text so you can paste it into GitHub. Without `xclip`, run `base64 -w0 sada-release.jks` and copy the printed text.

Never commit the keystore.

## Cut a release

1. Update `versionCode` and `versionName` in `app/build.gradle.kts`. `versionName` is the tag without the `v` (for example `1.0.0-beta.1`), so Obtainium sees the installed app as up to date.
2. Move the entries under `## [Unreleased]` in `CHANGELOG.md` into a new section for the version, for example `## [1.0.0-beta.1]`, and add its link at the bottom. The release body is taken from the section whose heading starts with the tag's version. A tag with no section of its own, like `v1.0.0-beta.2`, falls back to the `1.0.0` section.
3. Commit, then tag and push:

```bash
# Create an annotated tag for the version
git tag -a v1.0.0-beta.1 -m "Sada 1.0.0-beta.1"
# Push the tag, which starts the release workflow
git push origin v1.0.0-beta.1
```

Every tag, beta ones included, is published as a normal release marked latest, so it shows on the repository page, `releases/latest` points to it, and Obtainium finds it with its default settings. The beta label lives in the version name. The build fails instead of falling back to the debug key if any signing secret is missing or empty. The workflow attaches `sada-<version>.apk` and `sada-<version>.apk.sha256` to the GitHub Release.

## Verify the APK

Check the signing certificate with `apksigner` (part of the Android SDK build-tools):

```bash
# Print the certificate that signed the APK and confirm the signature is valid
apksigner verify --print-certs sada-1.0.0-beta.1.apk
```

Compare the SHA-256 digest of the certificate with the one you expect, and check the download itself:

```bash
# Check the APK against the published checksum file
sha256sum -c sada-1.0.0-beta.1.apk.sha256
```

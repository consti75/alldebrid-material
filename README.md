# AllDebrid Material 3

Eigene Android-App für AllDebrid im **Material 3 Design** (Kotlin & Jetpack Compose), von Grund auf neu gebaut.

## Automatischer APK-Build (GitHub Actions)

Jeder Push auf `main` (sowie ein manueller Start im Tab **Actions**) baut automatisch eine fertige `.apk` und stellt sie als **Artifact** zum Download bereit:

- **Ohne Signierungs-Secrets:** Es wird automatisch eine **Debug-APK** (`alldebrid-material-debug-apk`) gebaut.
- **Mit Signierungs-Secrets:** Es wird automatisch eine **signierte Release-APK** (`alldebrid-material-release-apk`) gebaut, sodass neue Versionen sauber über bestehende Installationen aktualisiert werden können.

## GitHub Secrets für dauerhafte Updates (Release-Signierung)

Unter **Settings → Secrets and variables → Actions → New repository secret** folgende 4 Secrets anlegen:

| Secret-Name | Inhalt |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Deine `.jks`-Keystore-Datei als Base64-String |
| `KEYSTORE_PASSWORD` | Das Passwort des Keystores |
| `KEY_ALIAS` | Der Alias des Schlüssels (z. B. `alldebrid`) |
| `KEY_PASSWORD` | Das Passwort des Schlüssels |

> **Wichtig:** Bewahre die `.jks`-Datei und die Passwörter sicher auf — nur mit demselben Keystore können zukünftige APKs als Update über die installierte App installiert werden.

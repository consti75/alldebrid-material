# AllDebrid Material 3

Eigene, transparente Android-App für **AllDebrid** im **Material 3 Design** (Kotlin & Jetpack Compose), von Grund auf neu entwickelt.

## Funktionsumfang

- **Unlock:** Einzel- & Batch-Entsperrung (`/v4/link/unlock`), Metadaten-Prüfung (`/v4/link/infos`), Redirector-Auflösung (`/v4/link/redirector`), automatisches Polling für verzögerte Links (`/v4/link/delayed`), Stream-Qualitätsauswahl (`/v4/link/streaming`), Zwischenablage-Erkennung sowie Aktionen für Download, Stream, Kopieren, Teilen und Speichern.
- **Magnets & Torrents:** Magnet-URI/Hash-Upload (`/v4/magnet/upload`), `.torrent`-Datei-Upload (`/v4/magnet/upload/file`), Live-Statusliste mit Fortschritt, Geschwindigkeit & Seedern (`/v4.1/magnet/status`), rekursiver Dateibaum (`/v4/magnet/files`) zum Entsperren, Streamen & Downloaden einzelner Dateien, Neustart/Löschen, Pull-to-Refresh sowie optionale Hintergrund-Benachrichtigungen per **WorkManager**.
- **Hoster & Quotas:** Live-Status aller Hoster, Streams & Redirectors (`/v4/hosts`, `/v4/hosts/priority`) kombiniert mit persönlichen Tageslimits & Quotas (`/v4.1/user/hosts`) als Fortschrittsbalken, inklusive Suche & Online-Filter.
- **Verlauf & Gespeichert:** Gespeicherte Links (`/v4/user/links`) und Verlauf (`/v4/user/history`) mit Suche, Download, Stream, Kopieren, Speichern, Löschen und Verlauf-Leeren.
- **Account & Einstellungen:** Bequemer PIN-Login (`/v4.1/pin/get` & `/v4/pin/check`), E-Mail-Verifizierung (`/v4/user/verif`), manueller API-Key-Fallback, AES-256-GCM-verschlüsselte Token-Speicherung via Android Keystore, WebDAV-Schnellzugriff, Dynamic Color (Material You), Hell/Dunkel/System-Theme, eingebauter **Media3/ExoPlayer** + externe Player (VLC, MPV, MX Player, Auswahl), Android **DownloadManager** + externe Downloader (1DM, ADM, Auswahl).
- **Android-Integration & Mehrsprachigkeit:** Share-Sheet (`ACTION_SEND`), Intent-Filter für `magnet:`-Links und `.torrent`-Dateien, Material You Adaptive App-Icon (inkl. Monochrome) sowie Unterstützung für **Englisch, Deutsch, Französisch, Spanisch und Italienisch**.

## Automatischer APK-Build (GitHub Actions)

Jeder Push auf `main` (sowie ein manueller Start im Tab **Actions**) baut automatisch eine signierte Release-APK (`alldebrid-material-release-apk`) und stellt sie als Artifact zum Download bereit.

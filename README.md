# SlopNotes

An **offline-first, chat-style inbox** for Android designed for effortless raw note-taking and **AI-ready delta Markdown export**.

Dump scattered thoughts, voice-transcribed fragments, links, checklists, and photos into a clean messenger-style feed during the day—then export only what is new or modified in one structured Markdown bundle tailored for your AI assistant.

---

## Key Features

- **Delta Markdown Export with `reply_to` Context**
  - Tracks note states (`NEW`, `EXPORTED`, `MODIFIED`, `SKIPPED`) and auto-reverts `MODIFIED → EXPORTED` via SHA-256 content hashing if an edit is undone.
  - Automatically pulls already-exported parent notes into a compact **Context** section when you reply to older messages, plus one-tap **Rollback** on the latest export divider.
- **Multimodal Attachments (`note_ID_N.jpg`)**
  - Attach up to 10 photos per note (EXIF-normalized, compressed locally into `filesDir/media/`), view full-screen in-app, and export with canonical `note_ID_N.jpg` filenames as `.md + photos` or a single `.zip` archive.
- **5 AI Presets + Full Template Editor**
  - Built-in prompt formats for **Google Gemini**, **ChatGPT**, **Claude**, **Obsidian / Local MD**, and **Universal**, with an interactive onboarding flow, live Markdown template editor with variable chips, and independent export prompt language.
- **Interactive Checklists & Link Previews**
  - Messenger-friendly `- [ ]` / `- [x]` checklists with direct toggling inside feed bubbles, plus optional `<title>` enrichment for shared/saved URLs without duplicating preceding title lines.
- **System Integration & Shortcuts**
  - **Share Target** (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) for text, URLs, and images from any app.
  - **Quick Note Overlay** (`QuickNoteActivity`) launched over any app, including blind-entry mode when app lock is active.
  - **Quick Settings Tile** (`QuickNoteTileService`) in the Android shade (API 34+ `PendingIntent` + legacy API 26–33 fallback).
  - **Home Screen Widget** built with **Jetpack Glance** (`4x1` / `4x2+` responsive layout with "+ Note" & "Export" actions and lock-aware privacy).
- **Accessibility, Privacy & Personalization**
  - **5 Themes** (System, Light, Dark, AMOLED Black, Warm Sepia) + **Dyslexia-friendly Mode** bundled with the **Andika** font (full Latin, Cyrillic & Polish glyph coverage), wider letter/line spacing, no italics, font scale slider (`85%–140%`), bubble density, and `reduceMotion`.
  - **App Lock** via Android `BiometricPrompt` (fingerprint, face, or device PIN) with configurable auto-lock timeout and `FLAG_SECURE` Recents protection.
  - **6 Adaptive Launcher Icons** (`activity-alias`) + custom in-app header title.
- **Trash, Draft History & Local `.zip` Backup**
  - 30-day soft-delete Trash, automatic & manual draft snapshot recovery, and full local `.zip` backup/restore (all 5 Room tables, media files, and preferences) via Storage Access Framework.
- **9 Languages**
  - Full UI and AI prompt translations in **English, Русский, Українська, Polski, Español, Deutsch, Français, Italiano, Português** with per-app language switching (Android 8–16).

---

## Screenshots

| Feed & Themes | AI Export & Presets | Quick Note & Widget |
| :---: | :---: | :---: |
| ![Feed](docs/screenshots/feed.png) | ![Export](docs/screenshots/export.png) | ![Widget](docs/screenshots/widget.png) |

---

## Privacy

- **Zero trackers, zero analytics, zero cloud sync.** Everything lives strictly on your device in local Room SQLite, DataStore, and `filesDir/media/`.
- The `INTERNET` permission is used **solely** to optionally fetch HTML `<title>` tags for URLs you explicitly save or share into SlopNotes (disabled cleanly when offline).

---

## Architecture

Clean single-module **Kotlin + Jetpack Compose** MVVM architecture with manual dependency injection (`AppContainer` in `SlopNotesApp`):

- `data/db` — Room database (`version = 4`, explicit migrations `1→2→3→4`, DAOs, entities)
- `data/prefs` — DataStore `UserPreferences` & preference models
- `data/repository` — Transactional `NotesRepository`
- `domain/` — `MarkdownExportGenerator`, `PromptTemplateProvider`, `NoteContentHash`, `BackupManager`/`BackupSerializer`, `AppLockManager`, `AppIconManager`, `MediaStorageManager`, `LinkTitleFetcher`
- `ui/` — `FeedScreen`, `QuickNoteActivity`, `OnboardingScreen`, `SettingsScreen`, `PromptTemplateScreen`, `TrashScreen`, `LockScreen`
- `widget/` & `system/` — Jetpack Glance `SlopNotesWidget` & `QuickNoteTileService`

---

## Build & Install

### Requirements
- Android Studio / JDK 11+ (tested with Android Studio JBR)
- Android SDK `compileSdk 37`, `minSdk 26`, `targetSdk 37`

### Commands

```bash
# Run all unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build minified R8 release APK
./gradlew assembleRelease
```

### Signed Release Builds (Optional)

If `keystore.properties` is absent, `./gradlew assembleRelease` produces `app/build/outputs/apk/release/app-release-unsigned.apk`.

To produce a signed release APK, create `keystore.properties` in the repository root (git-ignored):

```properties
storeFile=path/to/your-release-key.jks
storePassword=yourStorePassword
keyAlias=yourKeyAlias
keyPassword=yourKeyPassword
```

---

## License

Licensed under the [MIT License](LICENSE).

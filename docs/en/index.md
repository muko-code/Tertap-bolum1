# Tertap

**Tertap** is a distraction-free, keyboard-first Android app for writing novels and short stories entirely offline. It supports Turkish and US English hyphenation, Knuth–Plass line breaking, and a live A5 book preview with mirror margins. You can export your work as PDF, PNG, an editable `.tertap` file, or plain text.

[![Download APK](https://img.shields.io/badge/Android-Download%20APK-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/muko-code/Tertap-bolum1/releases/latest/download/Tertap.apk) [Latest Release](https://github.com/muko-code/Tertap-bolum1/releases/latest)

Android may ask you to allow installation from unknown sources. Tertap works entirely offline and has no ads.

## Relationship to Termux

Tertap is a **GPL-3.0-only** derivative that adapts the open-source interface of [Termux for Android](https://github.com/termux/termux-app). **Tertap is not a terminal app.** It includes no terminal emulator, shell, `termux-shared` library, native bootstrap, or dependency on `com.termux` code. The writing engine (`tertap-core`) was built from scratch for Tertap.

| Adapted from Termux | Built for Tertap |
| --- | --- |
| Main screen, navigation drawer, and session list layouts | Local shelves, books, chapters, and pages |
| Extra Keys toolbar concept and command input field | Writing shortcuts, command parser, and command guide |
| Themes, styles, colors, and touch feedback resources | Text editor, typesetting engine, A5 preview, and export tools |

The four layouts and the style, theme, and color files listed in [NOTICE](../../NOTICE) currently total 428 lines of XML. The adaptation also includes four drawable resources. Parts of the Android manifest, Gradle configuration, and ProGuard rules come from the Termux project template.

![Tertap writing editor](../../fastlane/metadata/android/en-US/images/featureGraphic.png)

## Highlights

- **Bilingual interface and commands.** Use Turkish or US English throughout the app. Enter `help` or `rehber` at the `~ $` prompt to browse commands.
- **Offline typesetting.** Turkish hyphenation uses `hyph-tr` patterns, Turkish Language Association (TDK) rules, and apostrophe handling. A line ending in `Ankara'`, for example, gets no extra hyphen. US English uses `hyph-en-us` patterns. Knuth–Plass chooses line breaks across the entire paragraph.
- **Live A5 layout.** Enter `a5` to open book page settings or `a5 3` to preview the third A5 page. Margins and line spacing are saved per book. With **Mirror margins** on, the INNER binding margin sits on the left of odd pages and the right of even pages. The OUTER margin follows the opposite edge.
- **Export.** Save a book as an A5 PDF or editable `.tertap` file, or share it as plain text. Export an individual A5 page as a 300 DPI PNG. Measurement guides appear only in the preview.
- **Five bundled typefaces.** Choose Roboto Serif, Literata, Source Serif 4, Inter, or JetBrains Mono. Roboto Serif has variable axes for weight (`wght`), width (`wdth`), optical size (`opsz`), and grade (`GRAD`).
- **Local library and recovery.** Shelves, books, and pages stay on your device. Tertap writes to a temporary file before atomically replacing the main `.tertap` file. If the main file is damaged, Tertap can recover it from a valid `.tertap.bak` backup.
- **Privacy.** Tertap requests no internet permission, shows no ads, and requires no account.

## Build and test

Install JDK 17 and Android SDK Platform 36 (API 36). Run the Gradle wrapper from the repository root.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Development

The developer created the concept, designed the app, and directs the product. AI tools assist with code generation. The [continuous integration workflow](../../.github/workflows/build-apk.yml) verifies changes by building the app and running unit tests on GitHub Actions.

### Where the name comes from

**Tertap** combines “ter” from **Ter**mux with “tap” from ki**tap**, the Turkish word for “book.”

[Türkçe](../../README.md) · [Source code](https://github.com/muko-code/Tertap-bolum1) · [License](../../LICENSE.md) · [Attribution](../../NOTICE) · [Security](../../SECURITY.md) · [Privacy policy](https://muko-code.github.io/Tertap-bolum1/)

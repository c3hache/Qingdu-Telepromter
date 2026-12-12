<p align="center">
  <img src="docs/icon.svg" width="72" height="72" alt="Qingdu">
</p>

<h1 align="center">Qingdu Teleprompter</h1>

<p align="center">
  An offline Android teleprompter. Draw a reading area near the lens and keep your eyes on the camera.
</p>

<p align="center">
  <a href="README.md">简体中文</a> · <strong>English</strong>
  &nbsp;&nbsp;|&nbsp;&nbsp; <a href="https://github.com/c3hache/Qingdu-Telepromter/releases/tag/v1.0">v1.0</a> &nbsp;·&nbsp; <a href="LICENSE">MIT</a> &nbsp;·&nbsp; Android 8.0+ &nbsp;·&nbsp; 7 languages
</p>

<p align="center">
  <a href="https://github.com/c3hache/Qingdu-Telepromter/releases/download/v1.0/Qingdu-v1.0.apk">Download APK</a> &nbsp;·&nbsp;
  <a href="#first-take">First take</a> &nbsp;·&nbsp;
  <a href="docs/screenshots/en/settings.png">Settings</a> &nbsp;·&nbsp;
  <a href="#build">Build</a>
</p>

| Script library | Reading guide | Custom text area |
| :---: | :---: | :---: |
| <img src="docs/screenshots/en/library.png" alt="Four sample scripts in the library" width="244"> | <img src="docs/screenshots/en/reader.png" alt="A highlighted line above the playback controls" width="244"> | <img src="docs/screenshots/en/area.png" alt="A movable frame with handles on each corner" width="244"> |

## Install

Open **Releases → v1.0 → Assets** in this repository. Download `Qingdu-v1.0.apk` and open it on your Android phone.The source archives are for developers. You can [verify the APK](#verify-the-apk) before installing it.

If you have a preview signed with the same key, including 1.2.0, install the APK over it to keep your scripts. The first public version is **1.0** and its Android version code is **6**. Uninstalling clears your local library.

## First take

1. **Choose a script.** Open a sample or tap **New script** and paste your text. Tap **Start reading**.
2. **Bring the text close to the camera.** Tap **Area → Draw**, then drag diagonally to outline your reading area. Drag inside the frame to move it, or drag an edge or corner to resize it. Tap **Done**. Portrait and landscape layouts are saved separately and shared across scripts.
3. **Rehearse.** Press Play to start the countdown. Tap the text to pause or resume and swipe vertically to find your place. In full screen, pause to reveal **Exit full screen**.
4. **Record with your camera app.** Tap **Float**, allow Qingdu to display over other apps, then open your camera or streaming app. Drag **Move** to reposition the window, drag the triangle to resize it, and tap × to close. Your camera app records the video. Some apps block overlays.

## Make it yours

| Task | Controls |
| --- | --- |
| Set the pace | Tap **Speed** or use the volume keys. Speed counts non-space characters per minute. Reading times are estimates. |
| Improve readability | Change text size, line spacing, bold text, alignment and the reading line. Choose one of six palettes, including white on black and black on white. |
| Use a beam splitter | Mirror the text horizontally or vertically in Settings. The controls stay readable. |
| Use a keyboard or remote | Space or Enter toggles playback. Up and Down step through lines. Left and Right adjust speed. Bluetooth remotes must send the corresponding key events. |
| Organize scripts | Tap a cover to change it. Press and hold a script to select several, then add or remove favorites or delete the selection. |
| Change language | Open **Settings → Language**. Follow the system or choose Simplified Chinese, English, Spanish, French, German, Portuguese or Japanese. Existing script text stays in its original language. |

## Files and privacy

- **Word** imports text from common DOC (Word 97–2003) and DOCX files up to 16 MB. Images, scans and complex formatting are excluded. Save an unencrypted copy of password-protected documents first.
- **TXT and Markdown** files can be up to 512 KB. Supported encodings include UTF-8, UTF-16 with a BOM and GB18030. Markdown appears as plain text.
- **Local storage** holds scripts, reading positions, preferences and resized covers. No account is required. Qingdu requests no internet, camera, microphone or all-files access. You select individual files and images in the system picker. The overlay permission is optional.
- **Backups** can be made with **Share text**. Deleting a script leaves the original file alone. Uninstalling removes locally saved data.

## Verify the APK

Download `SHA256SUMS.txt` from the same release. In PowerShell, compare the SHA-256 value from this command with the one in the file.

```powershell
Get-FileHash .\Qingdu-v1.0.apk -Algorithm SHA256
```

On Linux, put both files in the same directory and run `sha256sum -c SHA256SUMS.txt`.

## Build

Qingdu uses Kotlin, Jetpack Compose and Material 3. Open the repository root in Android Studio. Install Android SDK Platform 37.0 and Build Tools 36.0.0, and choose a JDK compatible with Gradle 9.4.1. The first build downloads dependencies.

| Environment | Debug build |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleDebug` |
| macOS / Linux | `sh ./gradlew :app:assembleDebug` |

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Use the `:app:assembleRelease` task for an unsigned release build. Sign your own distribution with your own key. Android updates require a matching signature.

The application ID is `cn.qingdu.prompt`. A fresh install and an upgrade from preview 1.2.0 were checked on an Android 17 emulator.

## License

Qingdu Teleprompter is available under the [MIT License](LICENSE). Copyright © 2026 c3hache. Third-party dependencies retain their respective licenses.

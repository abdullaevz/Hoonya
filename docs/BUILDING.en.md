<img src="images/header-building.svg" width="100%" alt="">

# Building

[← Hoonya](../README.en.md) &nbsp;|&nbsp; [Azərbaycanca](BUILDING.md) · **English**

**On this page:** [Requirements](#requirements) · [Android Studio](#with-android-studio) · [Command line](#from-the-command-line) · [Gemini key](#gemini-key) · [Tests](#tests) · [Releasing](#releasing)

## Requirements

| Tool | Version |
|---|---|
| Android Studio | a release that supports AGP 9.4.0 |
| Android SDK | 37 |
| NDK | 27.2.12479018 |
| CMake | 3.22.1 |

Gradle 9.8.0 comes with the project. Install the NDK and CMake under **SDK Manager > SDK Tools**.

> [!IMPORTANT]
> Do not raise the AGP version above what your Android Studio supports, or the project will not open.

## With Android Studio

1. Open the project folder and wait for the sync to finish.
2. Turn on **USB debugging** on the phone and connect it.
3. Press **Run**.

The first build takes long, because llama.cpp is compiled from source.

## From the command line

Windows, PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

macOS and Linux:

```bash
./gradlew assembleDebug
```

If Java is not found, point `JAVA_HOME` to the `jbr` folder inside Android Studio.

The APKs are written to `app/build/outputs/apk/debug/`:

| File | Device |
|---|---|
| `app-arm64-v8a-debug.apk` | most modern phones |
| `app-armeabi-v7a-debug.apk` | old 32-bit phones, without Hy-MT3 |
| `app-x86_64-debug.apk` | emulator |

Install a new version over the old one. Uninstalling the app also removes the settings and the downloaded model.

## Gemini key

The project builds and runs without a key. The app then asks for one when Gemini is selected. Entering it in the app's settings is the recommended way.

If you build for your own phone only, you can also put it in `local.properties` in the project's root folder:

```properties
gemini.api.key=YOUR_OWN_KEY
```

> [!WARNING]
> This key can be extracted from the APK. Never give such an APK to anyone. To share one, leave the line empty and build again.

## Tests

Kotlin tests:

```powershell
.\gradlew.bat testDebugUnitTest
```

Tests for the page scripts, which need Node.js:

```powershell
node --test app/src/test/js/links.test.mjs app/src/test/js/comics.test.mjs
```

<details>
<summary><b>What each test checks</b></summary>

| Test | What it checks |
|---|---|
| `AddressTest` | the address bar: a site or a search |
| `BalloonsTest` | grouping lines into balloons |
| `ReadingsTest` | merging the two text readers |
| `ReadingOrderTest` | panels and reading order |
| `TurnQueueTest` | the reading queue |
| `TextEraserTest` | removing letters from artwork |
| `TranslateTest` | languages and splitting text |
| `EngineTest` | when Hy-MT3 rests, and cancelling it |
| `GeminiTest` | requests, answers, groups and backup models |
| `ProgressTest` | the progress line |
| `PageFailureTest` | why a page did not open |
| `ComicLanguageTest` | which language a comic is in |
| `NoteTest` | which message is shown, and the way back from a stopped page |
| `ReadingTest` | what gets into the reading list |
| `StringsTest` | that the three menu languages have the same texts |

</details>

The tests send no real Gemini requests. Screens and real websites are checked by hand on a phone.

## Trying the engine on a computer

Building the `app/src/main/cpp` folder outside Android gives a program called `engine-check`, which tries Hy-MT3 without a phone:

```text
engine-check <model.gguf> <text file>
```

## Releasing

- `versionCode` in `app/build.gradle.kts` has to grow with every APK, or it cannot be installed over the old one.
- Release signing is not set up yet.
- Signing keys, `local.properties` and APKs stay out of Git, see `.gitignore`.

---

← [Benchmarks](BENCHMARKS.en.md) &nbsp;|&nbsp; [All documents](../README.en.md#documentation) &nbsp;|&nbsp; [Roadmap](ROADMAP.en.md) →

<p align="center">
  <img src="docs/images/logo.svg" width="128" alt="Hoonya logo: an open book between two speech balloons">
</p>

# Hoonya

**English** · [Azərbaycanca](README.az.md)

An Android browser that translates websites and comics right where you read them. In manga, manhwa, manhua and webtoons, the original lettering is removed and the translation is written into the balloon.

**Version:** 0.10.3 (testing) · **Android:** 8.0 and newer · **Price:** free

![Original page next to the ML Kit and Hy-MT3 translations](muqayise/2_black_jack_dialoq.jpg)

*Left to right: original, ML Kit, Hy-MT3, translated into Turkish. Made with the text removal used before 0.8.0. "Say Hello to Black Jack" © Shuho Sato, free use permitted by the author.*

## What it does

- **Website text** is translated as you scroll. The layout and the links stay in place.
- **Comics** are read from the picture, and the lettering is replaced with the translation.
- **Reading order** is respected: panel by panel, right to left for manga and left to right for long strips.
- **The interface** comes in Azerbaijani, Turkish and English, with a light and a dark theme. Both can be changed in the settings.
- **Five translation languages:** Turkish, English, Spanish, Japanese and Chinese, in any direction. The source language can be detected automatically.
- **A progress line** under the address bar shows how much of the page is ready.
- **Continue reading:** the start page lists the comics you read last. This can be switched off.

## Translation engines

You pick one in the settings. ML Kit is the default.

| | Google ML Kit | Hy-MT3 | Google Gemini |
|---|---|---|---|
| Runs on | the phone | the phone | Google's servers |
| Internet | only to download language packs | only to download the model | always |
| Download | about 30 MB per language | 1.35 GB | none |
| Translates | websites and comics | websites and comics | comics only, ML Kit does the website |
| Context | sentence | balloon | whole page and the 5 balloons before it |
| Needs | language packs | a 64-bit phone | a free API key, and language packs for website text |

When the chosen engine cannot work, ML Kit steps in and the browser says why. More in [Translation engines](docs/TRANSLATION.md).

## Getting started

There is no published APK yet, so you have to build the app yourself.

1. Download the repository and open the folder in Android Studio.
2. Connect your phone by USB and press **Run**.
3. Tap the settings icon in the floating bar at the bottom, choose your languages and download the language packs.
4. Go back and type the address of a site.

For Gemini, create a free key in [Google AI Studio](https://aistudio.google.com) and enter it under **Gemini API key** in the settings.

Requirements, command line builds and tests: [Building](docs/BUILDING.md).

## Privacy

- There are no accounts, no ads and no Hoonya server.
- ML Kit and Hy-MT3 translate on the phone itself.
- **With Gemini, the text of the comic is sent to Google.** The picture is not. How Google handles data from free use depends on its terms.
- The list of comics you read, with the icons of the sites, stays on the phone. **Clear browsing data** deletes it.
- An API key entered in the settings is stored encrypted on the phone.
- The app downloads comic pictures from the site a second time, because a page script cannot read the pixels of a picture from another domain.

## Documentation

| Document | What it covers |
|---|---|
| [Changelog](CHANGELOG.md) | what changed in each version |
| [Architecture](docs/ARCHITECTURE.md) | how the code is organised and how a page is processed |
| [Translation engines](docs/TRANSLATION.md) | how ML Kit, Hy-MT3 and Gemini work |
| [Benchmarks](docs/BENCHMARKS.md) | speed, quality and test conditions |
| [Building](docs/BUILDING.md) | builds, tests and the API key |
| [Roadmap](docs/ROADMAP.md) | known issues and what comes next |
| [Plan journal](PLAN.md) (Azerbaijani only) | the first plan and a history of decisions |

## Built with

| Project | Used for | License |
|---|---|---|
| [llama.cpp](https://github.com/ggml-org/llama.cpp) v1.2.0 | running Hy-MT3 on the phone | [MIT](app/src/main/cpp/llama.cpp/LICENSE) |
| [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), PP-OCRv6 small | reading text from pictures | [Apache 2.0](app/src/main/assets/ppocr/LICENSE.txt) |
| [Hy-MT3 1.8B](https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF) | translation model, downloaded separately | Apache 2.0 |
| Google ML Kit | translation, language detection, text recognition | Google's terms |

The comic pages in `muqayise/` belong to their authors: "Say Hello to Black Jack" © Shuho Sato (free use permitted) and "Ubunchu!" © Hiroshi Seo, CC BY-NC 3.0.

No license has been chosen for Hoonya's own code yet.

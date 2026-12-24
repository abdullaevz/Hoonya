<p align="center">
  <img src="docs/images/hero.svg" width="100%" alt="Hoonya logo and a translated comic page">
</p>

<h1 align="center">Hoonya</h1>

<p align="center"><b>An Android browser that translates websites and comics right where you read them</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/version-0.10.3%20testing-FF5F49?style=flat-square&labelColor=23113B" alt="version: 0.10.3 testing">
  <img src="https://img.shields.io/badge/Android-8.0%2B-7A50BE?style=flat-square&labelColor=23113B" alt="Android: 8.0+">
  <img src="https://img.shields.io/badge/free-57349A?style=flat-square" alt="free">
</p>

<p align="center">
  <a href="#getting-started">Getting started</a> ·
  <a href="#translation-engines">Translation engines</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#documentation">Documentation</a>
</p>

<p align="center"><a href="README.md">Azərbaycanca</a> · <b>English</b></p>

---

In manga, manhwa, manhua and webtoons, the original lettering is removed and the translation is written into the balloon. Website text changes as you scroll, while the layout and the links stay in place.

<p align="center">
  <img src="muqayise/2_black_jack_dialoq.jpg" width="100%" alt="Original page next to the ML Kit and Hy-MT3 translations">
</p>

<p align="center"><sub>
  Left to right: original, ML Kit, Hy-MT3, translated into Turkish. Made with the text removal used before 0.8.0.<br>
  "Say Hello to Black Jack" © Shuho Sato, free use permitted by the author.
</sub></p>

## What it does

<table>
  <tr>
    <td width="50%" valign="top"><b>Comics</b><br>The lettering is read from the picture, removed and replaced with the translation.</td>
    <td width="50%" valign="top"><b>Website text</b><br>Translated as you scroll. The layout and the links stay.</td>
  </tr>
  <tr>
    <td width="50%" valign="top"><b>Reading order</b><br>Panel by panel: right to left for manga, left to right for long strips.</td>
    <td width="50%" valign="top"><b>Five translation languages</b><br>Turkish, English, Spanish, Japanese and Chinese, in any direction. The source language can be detected automatically.</td>
  </tr>
  <tr>
    <td width="50%" valign="top"><b>Progress line</b><br>Shows under the address bar how much of the page is ready.</td>
    <td width="50%" valign="top"><b>Continue reading</b><br>The start page lists the comics you read last. This can be switched off.</td>
  </tr>
  <tr>
    <td width="50%" valign="top"><b>Three menu languages</b><br>Azerbaijani, Turkish and English. Changed in the settings.</td>
    <td width="50%" valign="top"><b>Light and dark theme</b><br>Follows the phone, or is chosen in the settings.</td>
  </tr>
</table>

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

When the chosen engine cannot work, ML Kit steps in and the browser says why. More in [Translation engines](docs/TRANSLATION.en.md).

## Getting started

> [!NOTE]
> There is no published APK yet, so you have to build the app yourself.

1. Download the repository and open the folder in Android Studio.
2. Connect your phone by USB and press **Run**.
3. Tap the settings icon in the floating bar at the bottom, choose your languages and download the language packs.
4. Go back and type the address of a site.

For Gemini, create a free key in [Google AI Studio](https://aistudio.google.com) and enter it under **Gemini API key** in the settings.

Requirements, command line builds and tests: [Building](docs/BUILDING.en.md).

## Privacy

> [!IMPORTANT]
> **With Gemini, the text of the comic is sent to Google.** The picture is not. How Google handles data from free use depends on its terms.

- There are no accounts, no ads and no Hoonya server.
- ML Kit and Hy-MT3 translate on the phone itself.
- The list of comics you read, with the icons of the sites, stays on the phone. **Clear browsing data** deletes it.
- An API key entered in the settings is stored encrypted on the phone.
- The app downloads comic pictures from the site a second time, because a page script cannot read the pixels of a picture from another domain.

## Documentation

| Document | What it covers |
|---|---|
| [Changelog](CHANGELOG.en.md) | what changed in each version |
| [Architecture](docs/ARCHITECTURE.en.md) | how the code is organised and how a page is processed |
| [Translation engines](docs/TRANSLATION.en.md) | how ML Kit, Hy-MT3 and Gemini work |
| [Benchmarks](docs/BENCHMARKS.en.md) | speed, quality and test conditions |
| [Building](docs/BUILDING.en.md) | builds, tests and the API key |
| [Roadmap](docs/ROADMAP.en.md) | known issues and what comes next |
| [Plan journal](PLAN.md) (Azerbaijani only) | the first plan and a history of decisions |

## Built with

| Project | Used for | License |
|---|---|---|
| [llama.cpp](https://github.com/ggml-org/llama.cpp) v1.2.0 | running Hy-MT3 on the phone | [MIT](app/src/main/cpp/llama.cpp/LICENSE) |
| [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), PP-OCRv6 small | reading text from pictures | [Apache 2.0](app/src/main/assets/ppocr/LICENSE.txt) |
| [Hy-MT3 1.8B](https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF) | translation model, downloaded separately | Apache 2.0 |
| Google ML Kit | translation, language detection, text recognition | Google's terms |

The comic pages in `muqayise/` belong to their authors: "Say Hello to Black Jack" © Shuho Sato (free use permitted) and "Ubunchu!" © Hiroshi Seo, CC BY-NC 3.0.

## License

No license has been chosen for Hoonya's own code yet.

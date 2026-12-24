<img src="images/header-architecture.svg" width="100%" alt="">

# Architecture

[← Hoonya](../README.en.md) &nbsp;|&nbsp; [Azərbaycanca](ARCHITECTURE.md) · **English**

Hoonya is a single-activity Compose app. Websites open in an Android WebView. JavaScript added to the page finds text and pictures, and the Kotlin side reads them, translates them and sends the result back.

**On this page:** [Overview](#overview) · [Folders](#folders) · [Website text](#website-text) · [A comic page](#a-comic-page) · [The reading list](#the-reading-list) · [Memory](#memory) · [Security](#security-decisions) · [Adding an engine](#adding-a-translation-engine)

## Overview

```mermaid
flowchart LR
    JS["Script in the page"] -->|"text, picture address"| Bridge["PageBridge"]
    Bridge -->|"text"| Page["PageTranslator"]
    Bridge -->|"part of a picture"| Comics["ComicTranslator"]
    Comics -->|"balloon by balloon"| Page
    Comics -->|"whole page"| Gemini["GeminiTranslator"]
    Page --> Engines["ML Kit or Hy-MT3"]
    Engines -->|"translation"| Bridge
    Gemini -->|"translation"| Bridge
    Bridge -->|"text, patches, progress"| JS
    classDef page fill:#F5EFFB,stroke:#7A50BE,color:#23113B
    classDef app fill:#7A50BE,stroke:#57349A,color:#FFFFFF
    classDef engine fill:#FFD9D0,stroke:#FF5F49,color:#5C1609
    class JS page
    class Bridge,Page,Comics app
    class Gemini,Engines engine
```

The diagram is simplified: for comics, `ComicTranslator` letters the translation into the balloon before it goes back to the bridge.

## Folders

The Kotlin code is in `app/src/main/java/app/honya/browser/`.

| Folder | Responsibility | Main files |
|---|---|---|
| `browser/` | the WebView and messages to and from the page | `BrowserController`, `PageBridge` |
| `comics/` | from picture to balloon, and from balloon to patch | `ComicTranslator`, `BalloonPainter`, `TextEraser` |
| `translate/` | shared interfaces, languages, ML Kit | `TextTranslator`, `SceneTranslator`, `PageTranslator` |
| `engine/` | Hy-MT3: model, queue, speed test | `HyTranslator`, `HyEngine`, `ModelStore` |
| `gemini/` | Gemini: requests, queue, limits, key | `GeminiTranslator`, `GeminiPrompt`, `GeminiKey` |
| `history/` | the comics that were read, kept on the phone | `ReadingTracker`, `ReadingHistory`, `SiteIcons` |
| `data/` | saved settings, theme and app language | `SettingsStore`, `AppLocale` |
| `ui/` | Compose screens, colors and shared parts | `BrowserScreen`, `SettingsScreen`, `Theme`, `Parts` |

Other parts:

| Path | What it is |
|---|---|
| `app/src/main/assets/honya.js` | finds and replaces website text, counts progress |
| `app/src/main/assets/links.js` | finds where a link belongs in a translated sentence |
| `app/src/main/assets/comics.js` | finds comic pictures and lays the patches over them |
| `app/src/main/assets/ppocr/` | the PP-OCRv6 models |
| `app/src/main/cpp/` | the C++ layer for Hy-MT3, and llama.cpp |
| `tools/prepare_ppocr.py` | prepares the PP-OCRv6 model for the app |

## Website text

1. `honya.js` finds pieces of text. The visible ones are sent first, then those the reader is moving towards.
2. `PageTranslator` looks in its cache and otherwise asks the chosen engine.
3. The result is written into the same text nodes, so fonts, layout and scrolling do not change.

## A comic page

```mermaid
flowchart LR
    A["Pick the picture"] --> B["Read the text"] --> C["Order the balloons"] --> D["Translate"] --> E["Replace the text"]
    classDef page fill:#F5EFFB,stroke:#7A50BE,color:#23113B
    classDef app fill:#7A50BE,stroke:#57349A,color:#FFFFFF
    classDef engine fill:#FFD9D0,stroke:#FF5F49,color:#5C1609
    class A,E page
    class B,C app
    class D engine
```

### 1. Picking the picture

An `<img>` element counts as a comic when:

- it has finished loading and is at least 300 pixels wide itself;
- it is at least 240 pixels wide on the page and takes up at least 55% of the screen's width;
- it is at least 150 pixels tall. For flat strips that fill the width, 20 pixels are enough.

A picture more than twice as tall as it is wide is split into parts, and each part is processed on its own.

### 2. Reading

1. `PictureStore` downloads the picture. Downloads can overlap.
2. `TurnQueue` lets one part at a time be read, ordered by distance from the screen and then by position on the page.
3. ML Kit and PP-OCRv6 read the text, and `Readings` merges the two results.
4. `Balloons` groups the lines into balloons.
5. `ReadingOrder` finds the panels by their white gutters and puts the balloons in reading order.

For balloons cut between two pictures, the edge of the neighbouring picture is read too. Pages that end in an empty margin skip this step.

### 3. Translating

- **Gemini** gets all balloons of the page together.
- **ML Kit and Hy-MT3** get them one at a time.
- `PageTranslator` fills in any balloon Gemini leaves out.

### 4. Replacing the text

- **Balloons with a plain background:** only the letters are removed, and the outline and the art stay.
- **Text on artwork:** `TextEraser` separates the letters and their outline, and `Inpainter` fills the gap with pieces from around it. This runs in the background while the translation is on its way.
- The translation is written at a size that fits and sent to the page as a transparent PNG patch. The original picture never changes, so switching back to it is instant.

## The reading list

`ReadingTracker` watches the requests for comic pictures and never changes them. A page gets into the list when it stayed open for 5 seconds and has one of these:

- at least 3 different pictures that are upright or continue each other;
- pictures that together are at least 6 times as long as wide, such as one webtoon strip.

Nothing is recorded while the translation of comics is switched off, because then no pictures are requested. `ReadingHistory` keeps 100 pages, and `SiteIcons` the icon the site itself offers.

## Memory

Translations and pictures are in RAM and gone when the app closes. Only the settings, the reading list and the site icons are stored.

| What | Limit |
|---|---|
| Text translations | 6000 |
| Finished comic parts | 60 |
| Downloaded picture files | 40 MB |
| Parts in progress at once | 6 with Gemini, otherwise 1 plus the next one being read |

A large decoded picture is dropped as soon as it has been read. Only the area around each balloon is kept.

## Security decisions

- Web pages can send messages to `PageBridge`, so it only accepts text and pictures and only returns translations.
- `PictureStore` sends cookies only to the page's own origin and refuses addresses inside the local network.
- The Gemini key travels in a request header and not in the address, because addresses can end up in logs.
- The size and SHA-256 checksum of the Hy-MT3 file are verified after the download.
- HTTP sites are allowed, because this is a general browser.

## Adding a translation engine

1. Add a line to `TranslatorChoice`.
2. Implement `TextTranslator` for text, or `SceneTranslator` for whole comic pages.
3. Tell `Translators` when to pick it.
4. Create it in `HonyaViewModel` and describe it in `TranslatorSection`.

---

← [Translation engines](TRANSLATION.en.md) &nbsp;|&nbsp; [All documents](../README.en.md#documentation) &nbsp;|&nbsp; [Benchmarks](BENCHMARKS.en.md) →

<img src="docs/images/header-changelog.svg" width="100%" alt="">

# Changelog

[← Hoonya](README.en.md) &nbsp;|&nbsp; [Azərbaycanca](CHANGELOG.md) · **English**

Newest version first. Versions without a commit were not saved separately, and their changes are part of the next commit.

| Version | Main change |
|---|---|
| [**0.10**](#0103) | Reading list, better language detection and clearer messages |
| [**0.9**](#091) | New design, logo, dark theme and menu languages |
| [**0.8**](#083) | Page order and removing text from artwork |
| [**0.7**](#070) | Gemini became about 4 times faster |
| [**0.6**](#060) | Google Gemini was added |
| [**0.4-0.5**](#053) | Hy-MT3 runs on the phone |
| [**0.1-0.3**](#031) | The browser, comic translation, a second text reader |

## 0.10.3

*24 December 2026*

- When Gemini or Hy-MT3 stops working and ML Kit lacks a language pack, the notice says both and offers the download. Before, it claimed that ML Kit was translating.
- Balloons that nobody could translate are tried again once the pack has arrived. Pages that are finished stay as they are.
- No pack is asked for while Gemini translates a comic, also when the source language is chosen by hand.
- When a page stops, a card says so and why, with a way to open it again or go back. Before, the app silently returned to the start page.
- When the chosen Gemini model reaches its limit, a short notice names the model that took over, once for each model and limit.

## 0.10.2

*24 December 2026*

**Detecting the language of a comic**
- One picture no longer decides for the whole chapter. Each of the first pictures has a vote as large as its text, and looking stops when two with enough text agree.
- Pictures skipped before the language was known are translated afterwards.

**Reading with both readers**
- Words that only one reader got right are no longer lost. On the 30 test pages that happened 4 times and now never, with no added misreadings.
- PP-OCRv6 often reads a U in comic lettering as LI, UI or L. It is corrected when ML Kit confirms the word.
- One line across two balloons is cut at the gap. A second look at a balloon may not drop words.

**Progress line**
- A picture that does not load is tried up to 3 more times, with growing pauses, and does not count as finished. A site that answers 429 or 503 is left alone for a while.
- When nothing could be translated, a notice says whether the pictures did not load or the language was not recognised.

## 0.10.1

*24 December 2026*

- The reading list shows the icon of each site. It comes from the site itself while the page is open, and stays on the phone.

## 0.10.0

*24 December 2026 · committed together with 0.10.1*

- The start page shows the last comic page on a large card and up to 8 earlier ones below. The links to Wikipedia are gone.
- A page gets into the list when it holds a comic and stays open for 5 seconds. A comic has at least 3 different upright or joined pictures, or one strip at least 6 times as long as wide.
- Entries can be removed one by one and brought back. The list keeps 100 pages and never leaves the phone.
- New setting: keep reading history. Clearing the browsing data clears the list too.

## 0.9.1

*24 December 2026 · committed together with 0.10.1*

- New logo as the app icon, also for icons in the colors of the phone. The left balloon is a little lighter than in the original, to stand out in small sizes.
- The light and dark themes use the purple and coral of the logo instead of green.

## 0.9.0

*24 December 2026 · committed together with 0.10.1*

**New design**
- Material Expressive look with large round shapes, grouped cards, connected buttons and a wavy progress line.
- The tab bar is gone. The app opens on the start page, and a floating bar leads to the settings. It hides while scrolling down.
- The language pair of the page moved to the menu.
- Removing a language pack asks first.

**Settings**
- Theme: system, light or dark. Web pages keep their own colors.
- App language: Azerbaijani, Turkish or English. At first the phone's language decides. The open page stays when it changes.

**Inside**
- Material 3 1.5.0, because 1.4.0 keeps the Expressive elements to itself.
- The text readers load with the first page instead of with the browser tab.

## 0.8.3

*24 December 2026*

- Each Gemini model has its own limit per minute: 14 requests for the Flash-Lites, 4 for the others.
- The model list shows the free requests per day where they are known.
- **Hoonya standard** keeps the order 3.1 Flash-Lite, 3.5 Flash-Lite, Helium. An unreleased 0.8.2 build had Helium second, but it only has 20 free requests a day.

## 0.8.2

*24 December 2026 · committed together with 0.8.3*

- A page that does not open shows a clear message with the reason, a way back and a retry, instead of the WebView's own error page.
- The Gemini notice tells a full minute from a used up day.

## 0.8.1

*23 December 2026 · commit `13575cf`*

- The app's visible name is now **Hoonya**.
- The package name is still `app.honya.browser`, so an update keeps the settings and the downloaded model.

## 0.8.0

*23 December 2026 · committed together with 0.8.1*

**Page order**
- The page on the screen is always read first, and the queue is reordered while scrolling.
- Fixed the first pages being found late: the app was listening for loaded pictures in the wrong place.
- While a picture on the screen is still loading, the ones below wait for it for up to 4 seconds.
- Fixed the reversed reading direction on manga pages placed without gaps.

**Text on artwork**
- Only the letters and their outline are removed instead of a whole rectangle, and the gap is filled with the surrounding pattern.
- The new lettering takes its color, outline and slant from the original.
- Gemini recognises sound effects, words on clothes and watermarks, and leaves them alone.

## 0.7.0

*23 December 2026 · committed together with 0.8.1*

- Ten pages with Gemini take **13.6 to 14.4 seconds** instead of 50 to 70 (measured on a computer).
- The first two pages are sent alone and later ones in threes, with two requests at a time.
- If a model has not begun to answer after 1.5 seconds, the next model is asked as well.
- Balloons appear one by one while the answer is being written.
- The settings offer a choice of Gemini models and show the timing of the last page.

## 0.6.0

*23 December 2026 · committed together with 0.8.1*

- A third translation engine: **Google Gemini**, for comics only.
- All balloons of a page are sent together in reading order, with the last 5 balloons of the page before as context.
- "Reading direction" in the settings: automatic, right to left, left to right.
- The API key is checked in the settings and stored encrypted on the phone.

## 0.5.3

*23 December 2026 · commit `a2e2da1`*

- Hy-MT3 no longer rereads its instruction for every balloon: 0.77 instead of 1.02 seconds per balloon on a computer.
- While one picture is translated, the next one is downloaded and read.

## 0.5.2

*23 December 2026 · commit `7a9e4ed`*

- A speed test that is cut short shows what it measured and why it stopped.

## 0.5.1

*Committed together with 0.5.2*

- Fixed the screen freezing when the speed test started.
- Stopping the test is no longer reported as "the model gave no answer".

## 0.5.0

*Committed together with 0.5.2*

- A choice of translation engine in the settings: ML Kit or **Hy-MT3**.
- Hy-MT3 rests when the phone is hot or the battery is low, and ML Kit works in its place.
- A progress line for the translation at the bottom of the browser.
- All comic pictures of a page are translated without scrolling, the nearest first.

## 0.4.0

*Committed together with 0.5.2*

- The Hy-MT3 model can be downloaded in the settings, and llama.cpp is built into the app.
- A five minute test of speed, temperature and battery use.

## 0.3.1

*22 December 2026 · commit `15ef82b`, later restored to 0.3.0 (`003a2fd`)*

- Unloaded the text reader that was not selected. Taken back because it had not been requested.

## 0.3.0

- A second text reader: **PP-OCRv6 small**. The settings offer both together (default) or just one.

## 0.2.0

- Comic translation: finding balloons, removing the text and placing the translation.
- Long webtoon strips, balloons cut between two pictures, and vertical Japanese text.

## 0.1.1

- Sentences with links are translated whole, and the links stay in place.

## 0.1.0

- First version: browser, settings and translation of website text while scrolling.

---

← [Roadmap](docs/ROADMAP.en.md) &nbsp;|&nbsp; [All documents](README.en.md#documentation)

# Changelog

**English** · [Azərbaycanca](CHANGELOG.az.md)

Newest version first. Versions without a commit were not saved separately, and their changes are part of the next commit.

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

*23 December 2026 · commit `b288caf`*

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

*23 December 2026 · commit `486eaaa`*

- Hy-MT3 no longer rereads its instruction for every balloon: 0.77 instead of 1.02 seconds per balloon on a computer.
- While one picture is translated, the next one is downloaded and read.

## 0.5.2

*23 December 2026 · commit `add7927`*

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

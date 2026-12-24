<img src="images/header-roadmap.svg" width="100%" alt="">

# Roadmap

[← Hoonya](../README.en.md) &nbsp;|&nbsp; [Azərbaycanca](ROADMAP.md) · **English**

As of 0.10.3, 24 December 2026.

**On this page:** [Checked on a phone](#what-has-been-checked-on-a-phone) · [Known issues](#known-issues) · [Candidates for next](#candidates-for-next) · [Set aside](#set-aside-for-later) · [Before a release](#before-a-release) · [Settled decisions](#settled-decisions)

## What has been checked on a phone

| Part | Status |
|---|---|
| Translating website text | checked by the developer, works |
| Hy-MT3 speed and heat | measured in 0.5.2 on a Galaxy S25+ |
| Gemini translation | tried by the developer in 0.6.0 and 0.7.0 |
| Pages arriving in order | confirmed by the developer in 0.8.0 |
| Removing text from artwork | checked by the developer in 0.8.1, no problems |
| Design, themes and app language of 0.9 | **waiting for feedback** |
| Reading list and site icons of 0.10 | **waiting for feedback** |
| Hy-MT3 speedup in 0.5.3 | **not measured** |
| Reading time with Gemini | **not measured**, shown by the "Last page" line in the settings |

## Known issues

**Translation**
- A name that is also an ordinary word can change within a chapter: in the tests a character was "Carrot" in one place and "Havuç" in another.
- Gemini sometimes makes spelling mistakes, and it slows down when the servers are busy.
- Single words on clothes are still translated at times. ML Kit and Hy-MT3 cannot tell sound effects apart the way Gemini does.

**Pictures**
- Small traces of the lettering can remain on dense patterns, hair and faces.
- Long words are sometimes split over two lines.
- The reading order can be wrong when panels are slanted or overlap.
- Automatic mode can take a comic that reads left to right for manga. "Reading direction" in the settings changes that.

**Websites**
- Comics are not found on sites that show pictures through `canvas` or a CSS background.
- Notices at the start of a chapter and large banners count as pages and use up requests.
- Sites that open every comic page at its own address do not get into the reading list.
- Signing in with Google does not work in a WebView.
- Files cannot be downloaded. The page has to be opened in another browser.

## Candidates for next

The order is a suggestion, and none of these has been approved yet.

1. **A lasting translation cache.** A chapter opened again would appear at once, without new Gemini requests.
2. **More from the reading list.** Continue at the same picture, group the chapters of a manga, favorites.
3. **Manga mode.** Translate only the pictures, with one tap in the browser.
4. **ML Kit first, then the stronger engine.** Balloons appear at once and improve later. The text would change in front of the reader, so this needs a decision.
5. **Moving notices and banners to the end of the queue.**
6. **More context for Gemini.** Send the earlier text of the chapter along, after measuring what it costs in speed.
7. **A list of names,** if names turn out to change in real comics.

## Set aside for later

- Korean.
- Comic fonts closer to the original.
- Tabs and full screen video.
- Lower memory use of Hy-MT3 for phones with little memory.
- A mode that works on top of other apps.

## Before a release

- [ ] Choose a license for the repository
- [ ] Settle the package name, which cannot change after the first Play Store release
- [ ] Legal check of the names "Honya" and "Hoonya"
- [ ] Release signing
- [ ] Privacy policy, including the text sent to Gemini
- [ ] Tests on a range of phones

## Settled decisions

- The app and the services it uses stay with free options.
- Azerbaijani is not one of the translation languages.
- ML Kit is the default.
- Hy-MT3 does not use the two fastest cores.

---

← [Building](BUILDING.en.md) &nbsp;|&nbsp; [All documents](../README.en.md#documentation) &nbsp;|&nbsp; [Changelog](../CHANGELOG.en.md) →

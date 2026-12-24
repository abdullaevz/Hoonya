<img src="images/header-benchmarks.svg" width="100%" alt="">

# Benchmarks

[← Hoonya](../README.en.md) &nbsp;|&nbsp; [Azərbaycanca](BENCHMARKS.md) · **English**

All measurements were made on 22 and 23 December 2026. Each table names its conditions, because results from a computer can differ on a phone.

**On this page:** [In short](#in-short) · [Reading text](#reading-text) · [Translation quality](#translation-quality) · [Hy-MT3 speed](#hy-mt3-speed) · [Gemini speed](#gemini-speed) · [Read with care](#read-with-care)

## In short

| Measure | Result | Measured on |
|---|---|---|
| Text read correctly, both readers together | **94.2%** | Pepper&Carrot pages |
| Translation score (chrF++), ML Kit and Hy-MT3 | 38.7 and **42.6** | 159 balloons |
| Hy-MT3, one balloon | **1.35 s** | Galaxy S25+ |
| Gemini, 10 pages | **13.6-14.4 s** | a computer |

- **Reading text:** ML Kit and PP-OCRv6 together beat either one alone, so that is the default.
- **Translation quality:** Hy-MT3 and Gemini are better than ML Kit. Their scores are close, but only Gemini keeps the context.
- **Gemini speed:** most of the gain came from asking the next model instead of waiting for a slow one.

## Reading text

*45 pages. The table shows the share that was read correctly.*

| Material | ML Kit | PP-OCRv6 small | Together |
|---|---|---|---|
| Pepper&Carrot, 2246 words | 87.3% | 92.7% | 94.2%* |
| Printed manga, 76 text areas | 84% | 88% | 91-96%* |
| English manga, 24 text areas | 88% | 96% | 24/24 |

*\* The merging rule was measured separately on 30 pages: 94.2% on Pepper&Carrot, 69 of 76 on the printed manga. The 96% is what the two readers found between them in the first test.*

Reading one page in the emulator took 2.1-4.2 s with both, 1.8-3.9 s with PP-OCRv6 and 0.9-2.6 s with ML Kit.

## Translation quality

*English to Turkish, Pepper&Carrot. chrF++ measures similarity to a human translation, and higher is better.*

| Engine | 159 balloons | 145 balloons |
|---|---|---|
| ML Kit | 38.7 | 37.9 |
| Hy-MT2 | 39.9 | |
| Hy-MT3 | 42.6 | 42.2 |
| Gemini 3.5 Flash-Lite | | 42.5 |

The 145 balloons come from the 37 pages Gemini answered.

**Rated by hand with the engine names hidden, 52 balloons:**

| Engine | Good | Partly | Wrong |
|---|---|---|---|
| ML Kit | 18 | 14 | 20 |
| Hy-MT2 | 30 | 19 | 3 |
| Hy-MT3 | 33 | 16 | 3 |

### What context changes

On real manga pages, with all balloons sent to Gemini together:

| Original | ML Kit, one by one | Gemini, together |
|---|---|---|
| If you use **Wine**... (the program) | Şarap kullanıyorsanız ("wine", the drink) | Eğer Wine kullanırsan |
| Akane's right. | Akane'nin hakkı ("Akane's right to it") | Akane haklı |
| Uhm, hello? (on the phone) | Merhaba? (a greeting in person) | Alo? |

The same approach did not help Hy-MT3: 42.6 balloon by balloon, 41.8 with whole pages.

## Hy-MT3 speed

*Galaxy S25+, version 0.5.2, five minutes without a pause.*

| Measure | Result |
|---|---|
| One balloon | 1.35 s |
| Page with 10 balloons | 12.5 s |
| First and last minute | 1.36 s and 1.33 s, no slowdown |
| Battery temperature | from 36.7 °C to 38.3 °C |
| Battery used | 116 mAh |
| Memory | 2.8 GB |
| Loading the model | 2.84 s |

One balloon by number of cores: 1.72 s with 2, 0.95 s with 4, 0.88 s with 6.

The speedup in 0.5.3 was only measured on a computer: from 1.02 s to 0.77 s.

## Gemini speed

*On a computer, 10 pages in a row. Reading a picture was assumed to take 1 s per page, so 10 seconds of each result are reading.*

| Method | 10 pages | Requests |
|---|---|---|
| 0.6.0: page by page, 3.5 Flash-Lite | 50-70 s | 12-15 |
| Page by page, 3.1 Flash-Lite | 33-73 s | 11-14 |
| 5 requests at a time | 19-20 s | 11-13 |
| Groups with a backup model | 12-13 s | 5-8 |
| Single pages, 2 at a time, with a backup model | 11-12 s | 11-15 |
| **0.7.0: the last two combined** | **13.6-14.4 s** | |

The 0.7.0 row was measured with the app's own code, the others with a test script.

### Sending balloons together

| Per request | Requests for 159 balloons | Time per request |
|---|---|---|
| 1 page, about 4 balloons | 41 | 1-2 s |
| 25 balloons | 7 | 2-3 s |
| 50 balloons | 4 | 6-8 s |

There was no noticeable drop in quality.

### Page order

The order in which pages were read when the first picture was made to load late:

| Version | Order |
|---|---|
| 0.7.0 | 9, 10, 11, 12, 7, 8, 3, 2, 4, **1**, 5, 6 |
| 0.8.0 | **1**, 2, 3, 4, 5 ... 12 |

## Read with care

- Gemini's timing depends on how busy Google's servers are. Two pages of similar size took 1.3 s and 11.7 s on the same day.
- More than half of Gemini's answers change when the same request is repeated, so a difference of 1 or 2 points can be chance.
- The ratings by hand come from a small sample.
- How long the phone itself needs to read a page with Gemini selected has not been recorded yet.

---

← [Architecture](ARCHITECTURE.en.md) &nbsp;|&nbsp; [All documents](../README.en.md#documentation) &nbsp;|&nbsp; [Building](BUILDING.en.md) →

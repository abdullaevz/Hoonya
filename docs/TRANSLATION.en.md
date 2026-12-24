<img src="images/header-translation.svg" width="100%" alt="">

# Translation engines

[← Hoonya](../README.en.md) &nbsp;|&nbsp; [Azərbaycanca](TRANSLATION.md) · **English**

There are three engines, and the reader picks one in the settings. See [Benchmarks](BENCHMARKS.en.md) for how the numbers were measured.

**On this page:** [Which one to choose](#which-one-to-choose) · [ML Kit](#google-ml-kit) · [Hy-MT3](#hy-mt3) · [Gemini](#google-gemini) · [Adult content](#adult-content) · [API key](#api-key)

## Which one to choose

| Goal | Engine |
|---|---|
| It should just work and be light on the battery | **ML Kit** |
| Meaning and context in comics matter, and there is internet | **Gemini** |
| Text should stay on the phone, but read better than ML Kit | **Hy-MT3** |

## Google ML Kit

- The default, and the stand-in when another engine cannot work.
- It translates sentence by sentence and goes through English. That is the main reason meaning gets lost from Japanese to Turkish.
- Each language needs a pack of about 30 MB. English is included.

## Hy-MT3

A model from Tencent with 1.8 billion parameters (Q4_K_M) that runs on the phone with llama.cpp.

- The file is 1.35 GB. It comes from Hugging Face and is verified with SHA-256.
- Each balloon is sent on its own, so the model does not see its neighbours. In tests, adding them did not help a model of this size.
- Comics are translated before the text around them.
- It uses 4 processor threads. The two fastest cores are left free on purpose.

**When it rests.** ML Kit takes over in these cases:

| Reason | Stops | Resumes |
|---|---|---|
| Heat | battery at 45 °C, or Android reports severe heat | below 42 °C |
| Battery | 15% or less while unplugged | above 20%, or when plugged in |
| Error | the model cannot be opened | when Hy-MT3 is selected again or the app restarts |

The model leaves memory 5 seconds after the app goes to the background.

## Google Gemini

Gemini translates comics only. Ordinary website text stays with ML Kit, so it does not use up the free requests.

### How pages are sent

```text
Request 1: page 1           alone
Request 2: page 2           alone, at the same time as 1
Request 3: pages 3, 4, 5    together
Request 4: pages 6, 7, 8    together
```

| Rule | Value | Reason |
|---|---|---|
| First pages sent alone | 2 | the first balloon appears sooner |
| Group size | 3 pages, 45 balloons at most | fewer requests, shared context |
| Wait for a group to fill | 2.5 s | sites with few pictures do not get stuck |
| Requests at a time | 2 | 5 at a time brought no further gain |
| Page on the screen | no waiting, alone, as a third request if needed | the reader is looking at it |
| Per model and minute | 14 requests at most for the Flash-Lites, 4 for the others | one below the free limits of 15 and 5 |

### What a request contains

Only the text that was read is sent, never the picture:

```json
{
  "previous": [{ "text": "However...", "tr": "Ancak..." }],
  "balloons": [
    { "id": 1, "text": "If you use wine..." },
    { "id": 2, "text": "Most of your sexy anime girl games!" }
  ]
}
```

- `previous` holds the last 5 balloons of the page before and is only context.
- `id` brings each translation back to its balloon.
- `skip` in the answer marks sound effects, words on clothes, signatures and watermarks. That text stays as drawn.
- The instruction asks the model to correct reading mistakes, keep names unchanged and be brief.

The full instruction is in `GeminiPrompt.kt`.

### When a model is slow

**Hoonya standard** uses the models in this order:

```mermaid
flowchart LR
    A["3.1 Flash-Lite"] --> B["3.5 Flash-Lite"] --> C["Helium"] -->|"missing balloons"| D["ML Kit"]
    classDef page fill:#F5EFFB,stroke:#7A50BE,color:#23113B
    classDef app fill:#7A50BE,stroke:#57349A,color:#FFFFFF
    classDef engine fill:#FFD9D0,stroke:#FF5F49,color:#5C1609
    class A,B,C engine
    class D app
```

1. `gemini-3.1-flash-lite`
2. `gemini-3.5-flash-lite`
3. `gemini-helium`

If a model does not deliver its first balloon in time, the next one is asked as well, and the first to answer wins. The waiting time depends on the model and is 1.5 seconds for the first. If an answer stalls for 3 seconds halfway, the remaining balloons go to another model. ML Kit completes any balloon that is still missing at the end.

Free limits seen in AI Studio on 24 December 2026:

| Model | Per minute | Per day |
|---|---|---|
| 3.1 Flash-Lite, 3.5 Flash-Lite | 15 | 500 |
| Helium, 4 Hydrogen, 3.6 Flash | 5 | 20 |
| 4 Helium, 3.5 Flash | not known | not known |

Helium comes last because of its 20 requests a day, although it translated better than 3.5 Flash-Lite in the tests.

Another model can be chosen in the settings. It is then asked first, with the standard models as backup.

### Adult content

> [!NOTE]
> Gemini may refuse to translate NSFW (18+) or similar content. In that case ML Kit translates the missing balloons on the phone automatically. The quality may be lower, because ML Kit translates each balloon on its own, without context.

### API key

| Way | Where it is kept | Meant for |
|---|---|---|
| **Settings** | on the phone, encrypted with an Android Keystore key | every reader |
| **`local.properties`** | inside the APK, where it can be read | builds for your own phone only |

A key from the settings takes priority.

> [!WARNING]
> `local.properties` is not in Git, but giving someone an APK built this way means giving them the key.

Limits apply to the Google project and not to the key, so more keys in the same project do not raise them.

---

[All documents](../README.en.md#documentation) &nbsp;|&nbsp; [Architecture](ARCHITECTURE.en.md) →

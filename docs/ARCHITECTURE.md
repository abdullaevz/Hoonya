<img src="images/header-architecture.svg" width="100%" alt="">

# Arxitektura

[← Hoonya](../README.md) &nbsp;|&nbsp; **Azərbaycanca** · [English](ARCHITECTURE.en.md)

Hoonya bir ekranlı Compose tətbiqidir. Sayt Android WebView-da açılır, səhifəyə əlavə olunan JavaScript mətni və şəkilləri tapır, Kotlin tərəfi isə oxuyur, tərcümə edir və nəticəni geri göndərir.

**Bu sənəddə:** [Ümumi axın](#ümumi-axın) · [Qovluqlar](#qovluqlar) · [Sayt mətni](#sayt-mətni) · [Komiks səhifəsi](#komiks-səhifəsi) · [Oxuma siyahısı](#oxuma-siyahısı) · [Yaddaş](#yaddaş) · [Təhlükəsizlik](#təhlükəsizlik-qərarları) · [Yeni sistem əlavə etmək](#yeni-tərcümə-sistemi-əlavə-etmək)

## Ümumi axın

```mermaid
flowchart LR
    JS["Səhifədəki skript"] -->|"mətn, şəkil ünvanı"| Bridge["PageBridge"]
    Bridge -->|"mətn"| Page["PageTranslator"]
    Bridge -->|"şəkil hissəsi"| Comics["ComicTranslator"]
    Comics -->|"balon-balon"| Page
    Comics -->|"bütün səhifə"| Gemini["GeminiTranslator"]
    Page --> Engines["ML Kit və ya Hy-MT3"]
    Engines -->|"tərcümə"| Bridge
    Gemini -->|"tərcümə"| Bridge
    Bridge -->|"mətn, yamaq, tərəqqi"| JS
    classDef page fill:#F5EFFB,stroke:#7A50BE,color:#23113B
    classDef app fill:#7A50BE,stroke:#57349A,color:#FFFFFF
    classDef engine fill:#FFD9D0,stroke:#FF5F49,color:#5C1609
    class JS page
    class Bridge,Page,Comics app
    class Gemini,Engines engine
```

Sxem sadələşdirilib: komiksdə tərcümə körpüyə qayıtmazdan əvvəl `ComicTranslator` onu balona yazır.

## Qovluqlar

Kotlin kodu `app/src/main/java/app/honya/browser/` altındadır.

| Qovluq | Məsuliyyət | Əsas fayllar |
|---|---|---|
| `browser/` | WebView və səhifə ilə mesajlaşma | `BrowserController`, `PageBridge` |
| `comics/` | şəkildən balona, balondan yamağa | `ComicTranslator`, `BalloonPainter`, `TextEraser` |
| `translate/` | ortaq interfeyslər, dillər, ML Kit | `TextTranslator`, `SceneTranslator`, `PageTranslator` |
| `engine/` | Hy-MT3: model, növbə, sürət testi | `HyTranslator`, `HyEngine`, `ModelStore` |
| `gemini/` | Gemini: sorğu, növbə, limit, açar | `GeminiTranslator`, `GeminiPrompt`, `GeminiKey` |
| `history/` | oxunan komikslər, yalnız telefonda | `ReadingTracker`, `ReadingHistory`, `SiteIcons` |
| `data/` | saxlanan ayarlar, tema və tətbiq dili | `SettingsStore`, `AppLocale` |
| `ui/` | Compose ekranları, rənglər və ortaq hissələr | `BrowserScreen`, `SettingsScreen`, `Theme`, `Parts` |

Digər hissələr:

| Yer | Nədir |
|---|---|
| `app/src/main/assets/honya.js` | sayt mətnini tapır və əvəz edir, tərəqqini sayır |
| `app/src/main/assets/links.js` | tərcümə olunmuş cümlədə linkin yerini tapır |
| `app/src/main/assets/comics.js` | komiks şəkillərini tapır, yamaqları üstünə qoyur |
| `app/src/main/assets/ppocr/` | PP-OCRv6 modelləri |
| `app/src/main/cpp/` | Hy-MT3 üçün C++ qatı və llama.cpp |
| `tools/prepare_ppocr.py` | PP-OCRv6 modelini app üçün hazırlayan skript |

## Sayt mətni

1. `honya.js` mətn hissələrini tapır. Əvvəl görünən hissə, sonra oxucunun getdiyi istiqamət göndərilir.
2. `PageTranslator` yaddaşa baxır, yoxdursa seçilmiş sistemdən tərcüməni istəyir.
3. Nəticə eyni mətn düyünlərinə yazılır, ona görə şrift, düzülüş və sürüşmə dəyişmir.

## Komiks səhifəsi

```mermaid
flowchart LR
    A["Şəkil seçilir"] --> B["Yazı oxunur"] --> C["Balonlar sıralanır"] --> D["Tərcümə olunur"] --> E["Yazı dəyişir"]
    classDef page fill:#F5EFFB,stroke:#7A50BE,color:#23113B
    classDef app fill:#7A50BE,stroke:#57349A,color:#FFFFFF
    classDef engine fill:#FFD9D0,stroke:#FF5F49,color:#5C1609
    class A,E page
    class B,C app
    class D engine
```

### 1. Şəklin seçilməsi

Səhifədəki `<img>` elementi bu şərtlərlə komiks sayılır:

- tam yüklənib və öz eni ən azı 300 pikseldir;
- ekranda eni ən azı 240 pikseldir və ekranın ən azı 55%-ini tutur;
- hündürlüyü ən azı 150 pikseldir. Ekranı eninə dolduran nazik zolaqda 20 piksel bəsdir.

Hündürlüyü eninin 2 mislindən çox olan şəkil hissələrə bölünür. Hər hissə ayrıca işlənir.

### 2. Oxuma

1. `PictureStore` şəkli yükləyir. Yükləmələr paralel gedə bilər.
2. `TurnQueue` oxumağa eyni anda bir hissə buraxır. Növbə ekrana olan məsafəyə, sonra səhifədəki yerə görə qurulur.
3. Mətni ML Kit və PP-OCRv6 oxuyur, `Readings` iki nəticəni birləşdirir.
4. `Balloons` sətirləri balonlara yığır.
5. `ReadingOrder` panelləri ağ aralıqlarla tapır və balonları oxu sırasına düzür.

İki şəkil arasında kəsilən balon üçün qonşu şəklin kənarı da oxunur. Kənarı boş olan səhifədə bu addım atlanır.

### 3. Tərcümə

- **Gemini** səhifənin bütün balonlarını birlikdə alır.
- **ML Kit və Hy-MT3** balonları bir-bir alır.
- Gemini-nin buraxdığı balonu `PageTranslator` tamamlayır.

### 4. Yazının dəyişdirilməsi

- **Düz fonlu balon:** yalnız hərflər silinir, kontur və rəsm qalır.
- **Rəsm üstündəki yazı:** `TextEraser` hərfləri və konturunu ayırır, `Inpainter` boşluğu ətrafdakı parçalarla doldurur. Bu iş tərcümə gözlənilərkən arxa fonda gedir.
- Tərcümə yerinə sığan ölçüdə yazılır və şəffaf PNG yamağı kimi səhifəyə göndərilir. Orijinal şəkil dəyişmir, ona görə orijinala qayıtmaq dərhal olur.

## Oxuma siyahısı

`ReadingTracker` komiks şəkillərinin sorğularını yalnız izləyir, onları dəyişmir. Səhifə 5 saniyə açıq qalıbsa və bunlardan biri varsa, siyahıya düşür:

- dik və ya bir-birinə bitişik azı 3 fərqli şəkil;
- cəmi uzunluğu enindən azı 6 dəfə çox olan şəkillər, məsələn, bir webtoon zolağı.

Komiks tərcüməsi sönülü olanda şəkil sorğusu getmir, ona görə heç nə yazılmır. `ReadingHistory` 100 səhifə saxlayır, `SiteIcons` isə saytın özünün verdiyi ikonu.

## Yaddaş

Tərcümələr və şəkillər RAM-dadır, app bağlananda silinir. Yalnız ayarlar, oxuma siyahısı və sayt ikonları saxlanır.

| Nə | Hədd |
|---|---|
| Mətn tərcümələri | 6000 |
| Hazır komiks hissələri | 60 |
| Yüklənmiş şəkil faylları | 40 MB |
| Eyni anda işlənən hissə | Gemini ilə 6, digərləri ilə 1 və oxunan növbətisi |

Açılmış böyük şəkil oxunan kimi atılır, yaddaşda yalnız balonların ətrafı qalır.

## Təhlükəsizlik qərarları

- Səhifələr `PageBridge`-ə mesaj göndərə bilər, ona görə o, yalnız mətn və şəkil qəbul edib tərcümə qaytarır.
- `PictureStore` cookie-ləri yalnız səhifənin öz mənbəyinə göndərir və daxili şəbəkə ünvanlarını rədd edir.
- Gemini açarı sorğunun başlığında gedir, ünvanda yox, çünki ünvanlar jurnallara düşə bilər.
- Hy-MT3 faylı yükləndikdən sonra ölçüsü və SHA-256 cəmi yoxlanır.
- HTTP saytlarına icazə var, çünki bu, ümumi brauzerdir.

## Yeni tərcümə sistemi əlavə etmək

1. `TranslatorChoice`-a sətir əlavə et.
2. Mətn üçün `TextTranslator`, bütöv komiks səhifəsi üçün `SceneTranslator` interfeysini yaz.
3. `Translators`-da nə vaxt seçiləcəyini göstər.
4. `HonyaViewModel`-də obyekti yarat və `TranslatorSection`-da izahını əlavə et.

---

← [Tərcümə sistemləri](TRANSLATION.md) &nbsp;|&nbsp; [Bütün sənədlər](../README.md#sənədlər) &nbsp;|&nbsp; [Ölçmələr](BENCHMARKS.md) →

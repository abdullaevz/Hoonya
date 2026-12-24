<img src="images/header-translation.svg" width="100%" alt="">

# Tərcümə sistemləri

[← Hoonya](../README.md) &nbsp;|&nbsp; **Azərbaycanca** · [English](TRANSLATION.en.md)

Üç sistem var və istifadəçi Ayarlarda birini seçir. Rəqəmlərin hansı şəraitdə alındığı [Ölçmələr](BENCHMARKS.md) sənədindədir.

**Bu sənəddə:** [Hansını seçmək](#hansını-seçmək) · [ML Kit](#google-ml-kit) · [Hy-MT3](#hy-mt3) · [Gemini](#google-gemini) · [18+ məzmun](#18-məzmun) · [API açarı](#api-açarı)

## Hansını seçmək

| Məqsəd | Sistem |
|---|---|
| Sadəcə işləsin, batareya az getsin | **ML Kit** |
| Komiksdə məna və kontekst vacibdir, internet var | **Gemini** |
| Mətn telefondan çıxmasın, ML Kit-dən yaxşı olsun | **Hy-MT3** |

## Google ML Kit

- Defolt sistemdir və digərləri işləməyəndə onları əvəz edir.
- Mətni cümlə-cümlə, ingilis dili üzərindən tərcümə edir. Yapondan türkcəyə məna itkisinin əsas səbəbi budur.
- Hər dil üçün təxminən 30 MB paket lazımdır, ingilis dili hazır gəlir.

## Hy-MT3

Tencent-in 1.8 milyard parametrli modelidir (Q4_K_M), telefonda llama.cpp ilə işləyir.

- Fayl 1.35 GB-dır, Hugging Face-dən yüklənir və SHA-256 ilə yoxlanır.
- Hər balon ayrıca göndərilir, model qonşu balonları görmür. Sınaqda qonşu balonları vermək bu ölçüdə modelə kömək etmədi.
- Komikslər sayt mətnindən əvvəl tərcümə olunur.
- 4 prosessor axını işlədir. Ən sürətli iki nüvə qəsdən boş saxlanır.

**Dincəlmə qaydası.** Bu hallarda yerinə ML Kit işləyir:

| Səbəb | Dayanır | Davam edir |
|---|---|---|
| Qızma | batareya 45 °C və ya Android ciddi qızma bildirəndə | 42 °C-dən aşağı düşəndə |
| Batareya | şarjsız 15% və aşağı | 20%-dən yuxarı və ya şarja qoşulanda |
| Xəta | model açılmayanda | Hy-MT3 yenidən seçiləndə və ya app yenidən açılanda |

App fona keçəndən 5 saniyə sonra model yaddaşdan çıxır.

## Google Gemini

Yalnız komiksləri tərcümə edir. Pulsuz sorğular bitməsin deyə saytın adi mətni ML Kit-də qalır.

### Səhifə necə göndərilir

```text
Sorğu 1: səhifə 1          tək
Sorğu 2: səhifə 2          tək, 1-ci ilə eyni vaxtda
Sorğu 3: səhifə 3, 4, 5    birlikdə
Sorğu 4: səhifə 6, 7, 8    birlikdə
```

| Qayda | Dəyər | Səbəb |
|---|---|---|
| Tək göndərilən ilk səhifələr | 2 | ilk balon tez görünsün |
| Qrupun ölçüsü | 3 səhifə, ən çox 45 balon | sorğuya qənaət, ortaq kontekst |
| Qrupun dolmasını gözləmə | 2.5 s | az şəkilli səhifə ilişməsin |
| Paralel sorğu | 2 | 5 paralel sorğu əlavə qazanc vermədi |
| Ekrandakı səhifə | növbəsiz, tək, lazım olsa 3-cü sorğu | oxucu onu gözləyir |
| Bir modelə dəqiqədə | Flash-Lite modellərinə ən çox 14, digərlərinə 4 sorğu | pulsuz limitlərdən (15 və 5) bir az |

### Sorğunun içi

Şəkil yox, yalnız oxunmuş mətn gedir:

```json
{
  "previous": [{ "text": "However...", "tr": "Ancak..." }],
  "balloons": [
    { "id": 1, "text": "If you use wine..." },
    { "id": 2, "text": "Most of your sexy anime girl games!" }
  ]
}
```

- `previous` əvvəlki səhifənin son 5 balonudur və yalnız kontekst üçündür.
- `id` tərcüməni öz balonuna qaytarır.
- Cavabda `skip` səs effekti, paltar yazısı, imza və su nişanı deməkdir. Belə yazı olduğu kimi qalır.
- Göstəriş modeldən oxuma səhvlərini düzəltməyi, adları dəyişməməyi və qısa yazmağı istəyir.

Göstərişin tam mətni `GeminiPrompt.kt` faylındadır.

### Model ilişəndə

**Hoonya standart** seçimi modelləri bu sıra ilə işlədir:

```mermaid
flowchart LR
    A["3.1 Flash-Lite"] --> B["3.5 Flash-Lite"] --> C["Helium"] -->|"çatışmayan balonlar"| D["ML Kit"]
    classDef page fill:#F5EFFB,stroke:#7A50BE,color:#23113B
    classDef app fill:#7A50BE,stroke:#57349A,color:#FFFFFF
    classDef engine fill:#FFD9D0,stroke:#FF5F49,color:#5C1609
    class A,B,C engine
    class D app
```

1. `gemini-3.1-flash-lite`
2. `gemini-3.5-flash-lite`
3. `gemini-helium`

Model vaxtında ilk balonu verməsə, növbəti model də soruşulur və tez cavab verən qalır. Gözləmə vaxtı modeldən asılıdır, birinci üçün 1.5 saniyədir. Cavab yarıda 3 saniyə dayansa, qalan balonlar başqa modelə keçir. Axıra qədər tərcümə olunmayan balonu ML Kit tamamlayır.

AI Studio-da 24 dekabr 2026-da görünən pulsuz limitlər:

| Model | Dəqiqədə | Gündə |
|---|---|---|
| 3.1 Flash-Lite, 3.5 Flash-Lite | 15 | 500 |
| Helium, 4 Hydrogen, 3.6 Flash | 5 | 20 |
| 4 Helium, 3.5 Flash | məlum deyil | məlum deyil |

Helium sınaqda 3.5 Flash-Lite-dan yaxşı tərcümə etsə də, gündə 20 sorğuya görə sonuncudur.

Ayarlarda başqa model də seçmək olar. Seçilən model birinci soruşulur, standart modellər ehtiyatda qalır.

### 18+ məzmun

> [!NOTE]
> Gemini NSFW (18+) və bənzər məzmunu tərcümə etməkdən imtina edə bilər. Belə halda çatışmayan balonları telefondakı ML Kit avtomatik tərcümə edir. ML Kit balonları ayrı-ayrılıqda, kontekstsiz tərcümə etdiyi üçün keyfiyyət daha aşağı ola bilər.

### API açarı

| Yol | Harada saxlanır | Kimin üçün |
|---|---|---|
| **Ayarlar** | telefonda, Android Keystore açarı ilə şifrəli | hər istifadəçi |
| **`local.properties`** | APK-nın içində, oxuna bilər | yalnız öz telefonun üçün yığanda |

Ayarlardakı açar üstündür.

> [!WARNING]
> `local.properties` Git-ə düşmür, amma belə yığılmış APK-nı başqasına vermək açarı vermək deməkdir.

Limitlər açara yox, Google layihəsinə aiddir, ona görə eyni layihədə əlavə açar yaratmaq limiti artırmır.

---

[Bütün sənədlər](../README.md#sənədlər) &nbsp;|&nbsp; [Arxitektura](ARCHITECTURE.md) →

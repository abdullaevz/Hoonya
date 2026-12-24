<p align="center">
  <img src="docs/images/hero.svg" width="100%" alt="Hoonya loqosu və tərcümə olunmuş komiks səhifəsi">
</p>

<h1 align="center">Hoonya</h1>

<p align="center"><b>Saytları və komiksləri oxuduğun yerdə tərcümə edən Android brauzeri</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/versiya-0.10.3%20s%C4%B1naq-FF5F49?style=flat-square&labelColor=23113B" alt="versiya: 0.10.3 sınaq">
  <img src="https://img.shields.io/badge/Android-8.0%2B-7A50BE?style=flat-square&labelColor=23113B" alt="Android: 8.0+">
  <img src="https://img.shields.io/badge/pulsuz-57349A?style=flat-square" alt="pulsuz">
</p>

<p align="center">
  <a href="#başlamaq">Başlamaq</a> ·
  <a href="#tərcümə-sistemləri">Tərcümə sistemləri</a> ·
  <a href="#məxfilik">Məxfilik</a> ·
  <a href="#sənədlər">Sənədlər</a>
</p>

<p align="center"><b>Azərbaycanca</b> · <a href="README.en.md">English</a></p>

---

Manqa, manhwa, manhua və webtoon səhifələrində orijinal yazı silinir, tərcümə balonun içinə yazılır. Sayt mətni isə sürüşdürdükcə dəyişir, dizayn və linklər yerində qalır.

<p align="center">
  <img src="muqayise/2_black_jack_dialoq.jpg" width="100%" alt="Orijinal səhifə, ML Kit və Hy-MT3 tərcüməsi yan-yana">
</p>

<p align="center"><sub>
  Soldan sağa: orijinal, ML Kit, Hy-MT3. Şəkil 0.8.0-dan əvvəlki yazı silmə üsulu ilə hazırlanıb.<br>
  "Say Hello to Black Jack" © Shuho Sato, müəllif sərbəst istifadəyə icazə verib.
</sub></p>

## Nə edir

<table>
  <tr>
    <td width="50%" valign="top"><b>Komikslər</b><br>Yazı şəkildən oxunur, silinir və yerinə tərcümə yazılır.</td>
    <td width="50%" valign="top"><b>Sayt mətni</b><br>Sürüşdürdükcə tərcümə olunur, dizayn və linklər qalır.</td>
  </tr>
  <tr>
    <td width="50%" valign="top"><b>Oxu sırası</b><br>Panel-panel: manqada sağdan sola, uzun zolaqlarda soldan sağa.</td>
    <td width="50%" valign="top"><b>Beş tərcümə dili</b><br>Türk, ingilis, ispan, yapon, çin. İstənilən istiqamətdə, mənbə dili avtomatik də tanınır.</td>
  </tr>
  <tr>
    <td width="50%" valign="top"><b>Tərəqqi xətti</b><br>Ünvan sətrinin altında səhifənin nə qədərinin hazır olduğu görünür.</td>
    <td width="50%" valign="top"><b>Oxumağa davam et</b><br>Son oxunan komikslər başlanğıc səhifəsindədir. Söndürmək olur.</td>
  </tr>
  <tr>
    <td width="50%" valign="top"><b>Üç menyu dili</b><br>Azərbaycanca, türkcə və ingiliscə. Ayarlarda dəyişir.</td>
    <td width="50%" valign="top"><b>Ağ və qara tema</b><br>Telefonun temasına uyğunlaşır və ya Ayarlarda seçilir.</td>
  </tr>
</table>

## Tərcümə sistemləri

Ayarlarda biri seçilir. Defolt ML Kit-dir.

| | Google ML Kit | Hy-MT3 | Google Gemini |
|---|---|---|---|
| Harada işləyir | telefonda | telefonda | Google serverində |
| İnternet | yalnız dil paketini yükləmək üçün | yalnız modeli yükləmək üçün | həmişə |
| Yükləmə | dil başına təxminən 30 MB | 1.35 GB | yoxdur |
| Nəyi tərcümə edir | sayt və komiks | sayt və komiks | yalnız komiks, saytı ML Kit edir |
| Kontekst | cümlə | balon | bütün səhifə və əvvəlki 5 balon |
| Tələb | dil paketi | 64-bit telefon | pulsuz API açarı və sayt mətni üçün dil paketi |

Seçilmiş sistem işləyə bilməyəndə yerinə ML Kit keçir və səbəb brauzerdə yazılır. Ətraflı: [Tərcümə sistemləri](docs/TRANSLATION.md).

## Başlamaq

> [!NOTE]
> Hazır APK hələ dərc olunmayıb, app-i özün yığmalısan.

1. Repo-nu yüklə və qovluğu Android Studio-da aç.
2. Telefonu USB ilə qoş və **Run** düyməsinə bas.
3. Aşağıdakı üzən paneldə ayarlar ikonuna toxun, dilləri seç, dil paketini yüklə.
4. Geri qayıt və saytın ünvanını yaz.

Gemini üçün [Google AI Studio](https://aistudio.google.com)-da pulsuz açar yarat və Ayarlarda **Gemini API açarı** sətrinə yaz.

Tələblər, komanda sətri ilə yığma və testlər: [Qurma bələdçisi](docs/BUILDING.md).

## Məxfilik

> [!IMPORTANT]
> **Gemini seçiləndə komiksin mətni Google-a göndərilir.** Şəkil göndərilmir. Pulsuz istifadədə məlumatın necə işlənməsi Google-un şərtlərindən asılıdır.

- Hesab, reklam və Hoonya-ya məxsus server yoxdur.
- ML Kit və Hy-MT3 mətni telefonun özündə tərcümə edir.
- Oxunan komikslərin siyahısı və saytların ikonları yalnız telefonda qalır. **Brauzer məlumatlarını təmizlə** onu silir.
- Ayarlarda yazılan API açarı telefonda şifrəli saxlanır.
- Komiks şəkillərini app saytdan ikinci dəfə yükləyir, çünki səhifə skripti başqa domendəki şəklin piksellərini oxuya bilmir.

## Sənədlər

| Sənəd | Nə haqqında |
|---|---|
| [Dəyişikliklər](CHANGELOG.md) | hər versiyada nə dəyişib |
| [Arxitektura](docs/ARCHITECTURE.md) | kodun quruluşu və bir səhifənin yolu |
| [Tərcümə sistemləri](docs/TRANSLATION.md) | ML Kit, Hy-MT3 və Gemini necə işləyir |
| [Ölçmələr](docs/BENCHMARKS.md) | sürət, keyfiyyət və sınaq şərtləri |
| [Qurma bələdçisi](docs/BUILDING.md) | yığma, testlər, API açarı |
| [Yol xəritəsi](docs/ROADMAP.md) | məlum problemlər və növbəti işlər |
| [Plan jurnalı](PLAN.md) | ilkin plan və qərarların xronologiyası |

## İstifadə olunan layihələr

| Layihə | Nə üçün | Lisenziya |
|---|---|---|
| [llama.cpp](https://github.com/ggml-org/llama.cpp) v1.2.0 | Hy-MT3-ü telefonda işlətmək | [MIT](app/src/main/cpp/llama.cpp/LICENSE) |
| [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), PP-OCRv6 small | şəkildən mətn oxumaq | [Apache 2.0](app/src/main/assets/ppocr/LICENSE.txt) |
| [Hy-MT3 1.8B](https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF) | tərcümə modeli, app-dən ayrıca yüklənir | Apache 2.0 |
| Google ML Kit | tərcümə, dil tanıma, mətn oxuma | Google şərtləri |

`muqayise/` qovluğundakı komiks səhifələri müəlliflərinə məxsusdur: "Say Hello to Black Jack" © Shuho Sato (sərbəst istifadəyə icazə verilib) və "Ubunchu!" © Hiroshi Seo, CC BY-NC 3.0.

## Lisenziya

Hoonya-nın öz kodu üçün lisenziya hələ seçilməyib.

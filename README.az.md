<p align="center">
  <img src="docs/images/logo.svg" width="128" alt="Hoonya loqosu: iki danışıq balonunun arasında açıq kitab">
</p>

# Hoonya

[English](README.md) · **Azərbaycanca**

Saytları və komiksləri oxuduğun yerdə tərcümə edən Android brauzeri. Manqa, manhwa, manhua və webtoon səhifələrində orijinal yazı silinir, tərcümə balonun içinə yazılır.

**Versiya:** 0.10.2 (sınaq mərhələsi) · **Android:** 8.0 və yuxarı · **Qiymət:** pulsuz

![Orijinal səhifə, ML Kit və Hy-MT3 tərcüməsi yan-yana](muqayise/2_black_jack_dialoq.jpg)

*Soldan sağa: orijinal, ML Kit, Hy-MT3. Şəkil 0.8.0-dan əvvəlki yazı silmə üsulu ilə hazırlanıb. "Say Hello to Black Jack" © Shuho Sato, müəllif sərbəst istifadəyə icazə verib.*

## Nə edir

- **Sayt mətni** sürüşdürdükcə tərcümə olunur, səhifənin dizaynı və linklər yerində qalır.
- **Komikslər** şəkildən oxunur, yazı silinir və tərcümə ilə əvəzlənir.
- **Oxu sırası** nəzərə alınır: panel-panel, manqada sağdan sola, uzun zolaqlarda soldan sağa.
- **İnterfeys** azərbaycanca, türkcə və ingiliscədir, ağ və qara teması var. İkisi də Ayarlarda dəyişir.
- **Beş tərcümə dili:** türk, ingilis, ispan, yapon, çin. İstənilən istiqamətdə, mənbə dili avtomatik də tanınır.
- **Tərəqqi xətti** ünvan sətrinin altında səhifənin nə qədərinin hazır olduğunu göstərir.
- **Oxumağa davam et:** başlanğıc səhifəsində son oxunan komikslər görünür. Bunu söndürmək olur.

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

Seçilmiş sistem işləyə bilməyəndə yerinə ML Kit keçir və səbəb brauzerdə yazılır. Ətraflı: [Tərcümə sistemləri](docs/TRANSLATION.az.md).

## Başlamaq

Hazır APK hələ dərc olunmayıb, app-i özün yığmalısan.

1. Repo-nu yüklə və qovluğu Android Studio-da aç.
2. Telefonu USB ilə qoş və **Run** düyməsinə bas.
3. Aşağıdakı üzən paneldə ayarlar ikonuna toxun, dilləri seç, dil paketini yüklə.
4. Geri qayıt və saytın ünvanını yaz.

Gemini üçün [Google AI Studio](https://aistudio.google.com)-da pulsuz açar yarat və Ayarlarda **Gemini API açarı** sətrinə yaz.

Tələblər, komanda sətri ilə yığma və testlər: [Qurma bələdçisi](docs/BUILDING.az.md).

## Məxfilik

- Hesab, reklam və Hoonya-ya məxsus server yoxdur.
- ML Kit və Hy-MT3 mətni telefonun özündə tərcümə edir.
- **Gemini seçiləndə komiksin mətni Google-a göndərilir.** Şəkil göndərilmir. Pulsuz istifadədə məlumatın necə işlənməsi Google-un şərtlərindən asılıdır.
- Oxunan komikslərin siyahısı və saytların ikonları yalnız telefonda qalır. **Brauzer məlumatlarını təmizlə** onu silir.
- Ayarlarda yazılan API açarı telefonda şifrəli saxlanır.
- Komiks şəkillərini app saytdan ikinci dəfə yükləyir, çünki səhifə skripti başqa domendəki şəklin piksellərini oxuya bilmir.

## Sənədlər

| Sənəd | Nə haqqında |
|---|---|
| [Dəyişikliklər](CHANGELOG.az.md) | hər versiyada nə dəyişib |
| [Arxitektura](docs/ARCHITECTURE.az.md) | kodun quruluşu və bir səhifənin yolu |
| [Tərcümə sistemləri](docs/TRANSLATION.az.md) | ML Kit, Hy-MT3 və Gemini necə işləyir |
| [Ölçmələr](docs/BENCHMARKS.az.md) | sürət, keyfiyyət və sınaq şərtləri |
| [Qurma bələdçisi](docs/BUILDING.az.md) | yığma, testlər, API açarı |
| [Yol xəritəsi](docs/ROADMAP.az.md) | məlum problemlər və növbəti işlər |
| [Plan jurnalı](PLAN.md) | ilkin plan və qərarların xronologiyası |

## İstifadə olunan layihələr

| Layihə | Nə üçün | Lisenziya |
|---|---|---|
| [llama.cpp](https://github.com/ggml-org/llama.cpp) v1.2.0 | Hy-MT3-ü telefonda işlətmək | [MIT](app/src/main/cpp/llama.cpp/LICENSE) |
| [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), PP-OCRv6 small | şəkildən mətn oxumaq | [Apache 2.0](app/src/main/assets/ppocr/LICENSE.txt) |
| [Hy-MT3 1.8B](https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF) | tərcümə modeli, app-dən ayrıca yüklənir | Apache 2.0 |
| Google ML Kit | tərcümə, dil tanıma, mətn oxuma | Google şərtləri |

`muqayise/` qovluğundakı komiks səhifələri müəlliflərinə məxsusdur: "Say Hello to Black Jack" © Shuho Sato (sərbəst istifadəyə icazə verilib) və "Ubunchu!" © Hiroshi Seo, CC BY-NC 3.0.

Hoonya-nın öz kodu üçün lisenziya hələ seçilməyib.

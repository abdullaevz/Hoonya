<img src="images/header-benchmarks.svg" width="100%" alt="">

# Ölçmələr

[← Hoonya](../README.md) &nbsp;|&nbsp; **Azərbaycanca** · [English](BENCHMARKS.en.md)

Bütün ölçmələr 22-23 dekabr 2026-da aparılıb. Hər cədvəldə şərait yazılıb, çünki kompüterdə alınan rəqəm telefonda fərqli ola bilər.

**Bu sənəddə:** [Qısa nəticə](#qısa-nəticə) · [Mətn oxuma](#mətn-oxuma) · [Tərcümə keyfiyyəti](#tərcümə-keyfiyyəti) · [Hy-MT3 sürəti](#hy-mt3-sürəti) · [Gemini sürəti](#gemini-sürəti) · [Ehtiyatla oxu](#ehtiyatla-oxu)

## Qısa nəticə

| Göstərici | Nəticə | Harada ölçülüb |
|---|---|---|
| Düzgün oxunan mətn, iki oxuyucu birlikdə | **94.2%** | Pepper&Carrot səhifələri |
| Tərcümə balı (chrF++), ML Kit və Hy-MT3 | 38.7 və **42.6** | 159 balon |
| Hy-MT3, bir balon | **1.35 s** | Galaxy S25+ |
| Gemini, 10 səhifə | **13.6-14.4 s** | kompüter |

- **Mətn oxuma:** ML Kit və PP-OCRv6 birlikdə ayrı-ayrılıqdan yaxşıdır, ona görə defolt budur.
- **Tərcümə keyfiyyəti:** Hy-MT3 və Gemini ML Kit-dən yaxşıdır. Balda bir-birinə yaxındırlar, konteksti isə Gemini saxlayır.
- **Gemini sürəti:** qazancın çoxu ləngiyən modeli gözləmədən növbətini soruşmaqdan gəldi.

## Mətn oxuma

*45 səhifə. Cədvəldə düzgün oxunan pay göstərilir.*

| Material | ML Kit | PP-OCRv6 small | Birlikdə |
|---|---|---|---|
| Pepper&Carrot, 2246 söz | 87.3% | 92.7% | 94.2%* |
| Çap manqası, 76 yazı yeri | 84% | 88% | 91-96%* |
| İngiliscə manqa, 24 yazı yeri | 88% | 96% | 24/24 |

*\* Birləşdirmə qaydası 30 səhifədə ayrıca ölçülüb: Pepper&Carrot 94.2%, çap manqası 69/76. 96% isə ilk sınaqda iki oxuyucunun birlikdə tapdığı paydır.*

Emulyatorda bir səhifənin oxunması: birlikdə 2.1-4.2 s, PP-OCRv6 1.8-3.9 s, ML Kit 0.9-2.6 s.

## Tərcümə keyfiyyəti

*İngiliscədən türkcəyə, Pepper&Carrot. chrF++ insan tərcüməsinə oxşarlığı göstərir, yüksək yaxşıdır.*

| Sistem | 159 balon | 145 balon |
|---|---|---|
| ML Kit | 38.7 | 37.9 |
| Hy-MT2 | 39.9 | |
| Hy-MT3 | 42.6 | 42.2 |
| Gemini 3.5 Flash-Lite | | 42.5 |

145 balonluq sınaq Gemini-nin cavab verdiyi 37 səhifəni əhatə edir.

**Adları gizlədilmiş əl qiymətləndirməsi, 52 balon:**

| Sistem | Yaxşı | Qismən | Səhv |
|---|---|---|---|
| ML Kit | 18 | 14 | 20 |
| Hy-MT2 | 30 | 19 | 3 |
| Hy-MT3 | 33 | 16 | 3 |

### Kontekstin təsiri

Real manqa səhifələrində bütün balonlar Gemini-yə birlikdə göndəriləndə:

| Orijinal | ML Kit, tək-tək | Gemini, birlikdə |
|---|---|---|
| If you use **Wine**... (proqram adı) | Şarap kullanıyorsanız | Eğer Wine kullanırsan |
| Akane's right. | Akane'nin hakkı | Akane haklı |
| Uhm, hello? (telefonda) | Merhaba? | Alo? |

Hy-MT3-də eyni üsul kömək etmədi: balon-balon 42.6, bütün səhifə 41.8.

## Hy-MT3 sürəti

*Galaxy S25+, versiya 0.5.2, 5 dəqiqə fasiləsiz test.*

| Göstərici | Nəticə |
|---|---|
| Bir balon | 1.35 s |
| 10 balonluq səhifə | 12.5 s |
| İlk və son dəqiqə | 1.36 s və 1.33 s, yavaşlama yoxdur |
| Batareya temperaturu | 36.7 °C-dən 38.3 °C-yə |
| Batareya sərfi | 116 mAh |
| Yaddaş | 2.8 GB |
| Modelin açılması | 2.84 s |

Nüvə sayına görə bir balon: 2 nüvə 1.72 s, 4 nüvə 0.95 s, 6 nüvə 0.88 s.

0.5.3-dəki sürətləndirmə yalnız kompüterdə ölçülüb: 1.02 s-dən 0.77 s-yə.

## Gemini sürəti

*Kompüterdə, 10 ardıcıl səhifə. Şəklin oxunmasına şərti olaraq səhifə başına 1 s verilib, yəni 10 saniyə oxumaya gedir.*

| Üsul | 10 səhifə | Sorğu sayı |
|---|---|---|
| 0.6.0: səhifə-səhifə, 3.5 Flash-Lite | 50-70 s | 12-15 |
| Səhifə-səhifə, 3.1 Flash-Lite | 33-73 s | 11-14 |
| 5 paralel sorğu | 19-20 s | 11-13 |
| Qruplar və ehtiyat model | 12-13 s | 5-8 |
| Tək səhifələr, 2 paralel, ehtiyat model | 11-12 s | 11-15 |
| **0.7.0: son iki üsulun birləşməsi** | **13.6-14.4 s** | |

0.7.0 sətri app-in öz kodu ilə, qalanları sınaq skripti ilə ölçülüb.

### Balonları birlikdə göndərmək

| Bir sorğuda | 159 balon üçün sorğu | Bir sorğunun vaxtı |
|---|---|---|
| 1 səhifə, təxminən 4 balon | 41 | 1-2 s |
| 25 balon | 7 | 2-3 s |
| 50 balon | 4 | 6-8 s |

Keyfiyyətdə nəzərəçarpan düşmə görünmədi.

### Səhifə növbəsi

İlk şəkil qəsdən gec yüklənəndə oxunma sırası:

| Versiya | Sıra |
|---|---|
| 0.7.0 | 9, 10, 11, 12, 7, 8, 3, 2, 4, **1**, 5, 6 |
| 0.8.0 | **1**, 2, 3, 4, 5 ... 12 |

## Ehtiyatla oxu

- Gemini-nin vaxtı Google serverinin yükündən asılıdır. Oxşar ölçülü iki səhifə eyni gün 1.3 s və 11.7 s çəkib.
- Eyni sorğu təkrar göndəriləndə Gemini cavablarının yarıdan çoxu dəyişir, ona görə 1-2 ballıq fərq təsadüfi ola bilər.
- Əl qiymətləndirməsi kiçik nümunədədir.
- Gemini rejimində telefonun özündə oxuma vaxtı hələ yazılmayıb.

---

← [Arxitektura](ARCHITECTURE.md) &nbsp;|&nbsp; [Bütün sənədlər](../README.md#sənədlər) &nbsp;|&nbsp; [Qurma bələdçisi](BUILDING.md) →

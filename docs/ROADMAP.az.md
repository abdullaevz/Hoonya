# Yol xəritəsi

[English](ROADMAP.md) · **Azərbaycanca**

Vəziyyət: 0.8.1, 24 dekabr 2026.

## Telefonda nə yoxlanıb

| Hissə | Vəziyyət |
|---|---|
| Sayt mətninin tərcüməsi | istifadəçi yoxlayıb, işləyir |
| Hy-MT3 sürəti və qızma | 0.5.2-də Galaxy S25+ ilə ölçülüb |
| Gemini tərcüməsi | istifadəçi 0.6.0 və 0.7.0-ı sınayıb |
| Səhifələrin sıra ilə gəlməsi | istifadəçi 0.8.0-da təsdiqləyib |
| Rəsm üstündəki yazının silinməsi | **rəy gözlənilir** |
| 0.5.3-dəki Hy-MT3 sürətləndirməsi | **ölçülməyib** |
| Gemini rejimində oxuma vaxtı | **ölçülməyib**, Ayarlardakı "Son sayfa" sətri göstərir |

## Məlum problemlər

**Tərcümə**
- Adlar bölüm boyu dəyişə bilir: eyni personaj bir yerdə "Carrot", başqa yerdə "Havuç" olur.
- Gemini bəzən yazı səhvi edir, server yüklü olanda ləngiyir.
- Tək sözlü paltar yazısı bəzən yenə tərcümə olunur. ML Kit və Hy-MT3 səs effektlərini Gemini kimi ayıra bilmir.

**Şəkil**
- Sıx naxış, saç və üz üzərində yazının xırda izi qala bilər.
- Uzun söz bəzən iki sətrə bölünür.
- Əyri kəsilmiş və ya üst-üstə düşən panellərdə oxu sırası səhv ola bilər.
- Soldan sağa oxunan komiksi avtomatik rejim manqa saya bilər. Ayarlardakı "Okuma yönü" ilə dəyişdirilir.

**Saytlar**
- Şəkli `canvas` və ya CSS fonu ilə göstərən saytlarda komiks tapılmır.
- Bölümün əvvəlindəki elan və böyük bannerlər səhifə sayılır və sorğu tutur.
- WebView-da Google ilə giriş işləmir.
- Fayl yükləmək olmur, səhifəni başqa brauzerdə açmaq lazımdır.

## Növbəti namizədlər

Sıra tövsiyədir, heç biri hələ təsdiqlənməyib.

1. **Adlar siyahısı.** Bölümdəki adları yadda saxlayıb hər sorğuya əlavə etmək.
2. **Daimi tərcümə yaddaşı.** Bölüm təkrar açılanda dərhal görünsün, Gemini sorğusu getməsin.
3. **Manqa modu.** Yalnız şəkilləri tərcümə etmək, brauzerdən bir toxunuşla.
4. **Əvvəl ML Kit, sonra güclü sistem.** Balon dərhal görünür, sonra yaxşılaşır. Mətn oxucunun gözü qarşısında dəyişir, ona görə qərar lazımdır.
5. **Elan və bannerləri növbənin sonuna keçirmək.**

## Sonraya saxlanılanlar

- Koreya dili.
- Orijinala oxşar komiks şriftləri.
- Tablar, əlfəcinlər, tarixçə, tam ekran video.
- Az yaddaşlı telefonlar üçün Hy-MT3 qənaəti.
- Başqa app-lərin üstündə işləyən rejim.

## Buraxılışdan əvvəl

- [ ] Repo üçün lisenziya seçmək
- [ ] Paket adını qəti müəyyən etmək, ilk Play Store buraxılışından sonra dəyişmir
- [ ] "Honya" və "Hoonya" adlarının hüquqi yoxlaması
- [ ] Release imzası
- [ ] Məxfilik siyasəti, Gemini-yə mətn göndərilməsi də daxil
- [ ] Müxtəlif telefonlarda sınaq

## Sabit qərarlar

- App və istifadə etdiyi sistemlər pulsuz variantlarda qalır.
- Azərbaycan dili tərcümə dilləri arasında yoxdur.
- ML Kit defoltdur.
- Hy-MT3 ən sürətli iki nüvəni işlətmir.

<img src="docs/images/header-changelog.svg" width="100%" alt="">

# Dəyişikliklər

[← Hoonya](README.md) &nbsp;|&nbsp; **Azərbaycanca** · [English](CHANGELOG.en.md)

Ən yeni versiya yuxarıdadır. Commit göstərilməyən versiyalar ayrıca saxlanmayıb, dəyişiklikləri növbəti commit-in içindədir.

| Versiya | Əsas yenilik |
|---|---|
| [**0.10**](#0103) | Oxuma siyahısı, dəqiq dil tanıma və aydın mesajlar |
| [**0.9**](#091) | Yeni dizayn, logo, qara tema və menyu dilləri |
| [**0.8**](#083) | Səhifə sırası və rəsm üstündəki yazının silinməsi |
| [**0.7**](#070) | Gemini təxminən 4 dəfə sürətləndi |
| [**0.6**](#060) | Google Gemini əlavə olundu |
| [**0.4-0.5**](#053) | Hy-MT3 telefonda işləyir |
| [**0.1-0.3**](#031) | Brauzer, komiks tərcüməsi, ikinci mətn oxuyucusu |

## 0.10.3

*24 dekabr 2026*

- Gemini və ya Hy-MT3 işləməyəndə ML Kit üçün dil paketi də yoxdursa, bildiriş ikisini də yazır və yükləməyi təklif edir. Əvvəl ML Kit-in tərcümə etdiyini yazırdı.
- Heç kimin tərcümə edə bilmədiyi balonlar paket gələndən sonra yenidən yoxlanır. Hazır səhifələrə toxunulmur.
- Gemini komiksi tərcümə edəndə paket istənilmir, mənbə dili əllə seçiləndə də.
- Səhifə dayananda kart bunu və səbəbini yazır, yenidən açmaq və geri qayıtmaq olur. Əvvəl app səssizcə başlanğıc səhifəsinə qayıdırdı.
- Seçilmiş Gemini modelinin limiti bitəndə qısa bildiriş hansı modelin tərcümə etdiyini yazır, hər model və limit üçün bir dəfə.

## 0.10.2

*24 dekabr 2026*

**Komiksin dilinin tanınması**
- Bütün bölüm üçün artıq bir şəkil qərar vermir. İlk şəkillərin hər birinin yazısı qədər səsi var, kifayət qədər yazısı olan ikisi razılaşanda yoxlama dayanır.
- Dil bilinməmiş buraxılan şəkillər sonra tərcümə olunur.

**"Birlikdə" oxuma**
- Yalnız bir oxuyucunun düz oxuduğu söz itmir. 30 sınaq səhifəsində bu 4 dəfə baş verirdi, indi heç vaxt, səhv sözlər də artmayıb.
- PP-OCRv6 komiks şriftində U hərfini tez-tez LI, UI və ya L oxuyur. ML Kit sözü təsdiqləyəndə düzəldilir.
- İki balonun üstündən keçən bir sətir aralıqdan kəsilir. Balona ikinci baxış söz itirə bilməz.

**Tərəqqi xətti**
- Yüklənməyən şəkil artan fasilələrlə ən çox 3 dəfə yenidən yoxlanır və bitmiş sayılmır. 429 və ya 503 cavabı verən sayt bir müddət rahat buraxılır.
- Heç nə tərcümə olunmayanda bildiriş səbəbi yazır: şəkillər yüklənməyib və ya dil tanınmayıb.

## 0.10.1

*24 dekabr 2026*

- Oxuma siyahısında hər saytın öz ikonu görünür. İkon səhifə açıq olanda saytın özündən gəlir və telefonda saxlanır.

## 0.10.0

*24 dekabr 2026 · 0.10.1 ilə birlikdə commit olunub*

- Başlanğıc səhifəsində son komiks səhifəsi iri kartda, ondan əvvəlkilər (ən çox 8) aşağıda görünür. Wikipedia linkləri silindi.
- Səhifə komiksdirsə və 5 saniyə açıq qalıbsa, siyahıya düşür. Komiks sayılması üçün azı 3 fərqli dik və ya bir-birinə bitişik şəkil, ya da uzunluğu enindən azı 6 dəfə çox olan zolaq lazımdır.
- Hər sətir ayrıca silinir və geri qaytarılır. Ən çox 100 səhifə saxlanır, siyahı telefondan çıxmır.
- Yeni ayar: oxuma tarixçəsini saxla. Brauzer məlumatlarını təmizləmək siyahını da silir.

## 0.9.1

*24 dekabr 2026 · 0.10.1 ilə birlikdə commit olunub*

- Yeni logo app ikonu oldu, telefonun rənginə uyğunlaşan ikon üçün də var. Kiçik ölçüdə seçilsin deyə soldakı balon orijinaldan bir az açıqdır.
- Ağ və qara tema yaşıl əvəzinə logonun bənövşəyi və mərcan rənglərindədir.

## 0.9.0

*24 dekabr 2026 · 0.10.1 ilə birlikdə commit olunub*

**Yeni dizayn**
- Material Expressive: iri dairəvi formalar, qruplaşmış kartlar, bitişik düymələr, dalğalı tərəqqi xətti.
- Alt panel yoxdur. App başlanğıc səhifəsi ilə açılır, Ayarlara üzən paneldən keçilir. Panel aşağı sürüşdürəndə gizlənir.
- Səhifənin dil cütü menyuya keçdi.
- Dil paketi silinməzdən əvvəl təsdiq soruşulur.

**Ayarlar**
- Tema: sistem, ağ, qara. Veb səhifələrin öz rəngi dəyişmir.
- Tətbiqin dili: azərbaycanca, türkcə, ingiliscə. Əvvəlcə telefonun dili götürülür. Dil dəyişəndə açıq səhifə qalır.

**Daxildə**
- Material 3 1.5.0, çünki 1.4.0-da Expressive elementləri açıq deyil.
- Mətn oxuyucuları brauzer bölməsi ilə yox, ilk səhifə ilə yüklənir.

## 0.8.3

*24 dekabr 2026*

- Hər Gemini modelinin öz dəqiqəlik limiti var: Flash-Lite modellərinə 14, digərlərinə 4 sorğu.
- Model siyahısında gündəlik pulsuz sorğu sayı yazılır (məlum olanlarda).
- **Hoonya standart** sırası: 3.1 Flash-Lite, 3.5 Flash-Lite, Helium. Paylaşılmayan 0.8.2-də Helium ikinci idi, amma onun gündə cəmi 20 pulsuz sorğusu var.

## 0.8.2

*24 dekabr 2026 · 0.8.3 ilə birlikdə commit olunub*

- Açılmayan səhifədə WebView-un öz xəta səhifəsi əvəzinə səbəbi yazan aydın mesaj, geri qayıtmaq və yenidən yoxlamaq düymələri çıxır.
- Gemini bildirişi dəqiqəlik limitlə günlük limiti ayırır.

## 0.8.1

*23 dekabr 2026 · commit `13575cf`*

- App-in görünən adı **Hoonya** oldu.
- Paket adı `app.honya.browser` olaraq qaldı ki, yeniləmədə ayarlar və yüklənmiş model itməsin.

## 0.8.0

*23 dekabr 2026 · 0.8.1 ilə birlikdə commit olunub*

**Səhifə sırası**
- Ekrandakı səhifə həmişə birinci oxunur, sürüşdürəndə növbə yenidən qurulur.
- İlk səhifələrin gec tapılması düzəldi: şəkillərin yüklənmə xəbəri səhv yerdən dinlənirdi.
- Ekrandakı şəkil hələ yüklənirsə, aşağıdakılar onu ən çox 4 saniyə gözləyir.
- Aralıqsız düzülmüş manqa səhifələrində tərs götürülən oxu yönü düzəldi.

**Rəsm üstündəki yazı**
- Bütün düzbucaq yox, yalnız hərflər və konturu silinir, altı ətrafdakı naxışla doldurulur.
- Yeni yazı rəngini, konturunu və əyriliyini orijinaldan götürür.
- Gemini səs effektini, paltar yazısını və su nişanını tanıyıb toxunmadan saxlayır.

## 0.7.0

*23 dekabr 2026 · 0.8.1 ilə birlikdə commit olunub*

- Gemini ilə 10 səhifə 50-70 saniyə əvəzinə **13.6-14.4 saniyəyə** hazır olur (kompüterdə ölçülüb).
- İlk iki səhifə tək, sonrakılar üç-üç göndərilir, eyni anda iki sorğu gedir.
- Model 1.5 saniyədə cavaba başlamasa, növbəti model də soruşulur.
- Balonlar cavab yazıldıqca bir-bir görünür.
- Ayarlarda Gemini modeli seçimi və son səhifənin vaxt göstəricisi.

## 0.6.0

*23 dekabr 2026 · 0.8.1 ilə birlikdə commit olunub*

- Üçüncü tərcümə sistemi: **Google Gemini**, yalnız komikslər üçün.
- Səhifənin balonları oxu sırası ilə birlikdə göndərilir, əvvəlki səhifənin son 5 balonu kontekst olur.
- Ayarlarda "Okuma yönü": avtomatik, sağdan sola, soldan sağa.
- API açarı Ayarlarda yoxlanır və telefonda şifrəli saxlanır.

## 0.5.3

*23 dekabr 2026 · commit `a2e2da1`*

- Hy-MT3 göstərişi hər balonda yenidən oxumur: kompüterdə balon 1.02 saniyədən 0.77 saniyəyə düşdü.
- Bir şəkil tərcümə olunarkən növbətisi yüklənib oxunur.

## 0.5.2

*23 dekabr 2026 · commit `7a9e4ed`*

- Yarımçıq kəsilən sürət testi ölçdüyünü və dayanma səbəbini göstərir.

## 0.5.1

*0.5.2 ilə birlikdə commit olunub*

- Sürət testi başlayanda ekranın donması düzəldi.
- Testi dayandırmaq artıq "model cavab vermədi" xətası kimi yazılmır.

## 0.5.0

*0.5.2 ilə birlikdə commit olunub*

- Ayarlarda tərcümə sistemi seçimi: ML Kit və **Hy-MT3**.
- Telefon qızanda və ya batareya azalanda Hy-MT3 dincəlir, yerinə ML Kit işləyir.
- Brauzerin altında tərcümənin tərəqqi xətti.
- Səhifədəki bütün komiks şəkilləri sürüşdürmədən, yaxından uzağa tərcümə olunur.

## 0.4.0

*0.5.2 ilə birlikdə commit olunub*

- Hy-MT3 modeli Ayarlardan yüklənir, llama.cpp app-ə daxil edilib.
- 5 dəqiqəlik sürət, temperatur və batareya testi.

## 0.3.1

*22 dekabr 2026 · commit `15ef82b`, sonra 0.3.0-a qaytarılıb (`003a2fd`)*

- Seçilməyən mətn oxuyucusunu yaddaşdan çıxarırdı. İstənilmədiyi üçün geri götürüldü.

## 0.3.0

- İkinci mətn oxuyucusu: **PP-OCRv6 small**. Ayarlarda ikisi birlikdə (defolt) və ya yalnız biri seçilir.

## 0.2.0

- Komiks tərcüməsi: balonların tapılması, yazının silinməsi, tərcümənin yerləşdirilməsi.
- Uzun webtoon zolaqları, iki şəkil arasında kəsilən balonlar və şaquli yapon yazısı.

## 0.1.1

- Link olan cümlələr bütöv tərcümə olunur, linklər yerində qalır.

## 0.1.0

- İlk versiya: brauzer, Ayarlar və sayt mətninin sürüşdürdükcə tərcüməsi.

---

← [Yol xəritəsi](docs/ROADMAP.md) &nbsp;|&nbsp; [Bütün sənədlər](README.md#sənədlər)

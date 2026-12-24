# Real-time tərcümə app-i (Android): plan

Tarix: 2026-12-22

> Bu sənəd ilkin plan və qərarların jurnalıdır, bəzi bölmələri köhnəlib. Cari vəziyyət: [README](README.md), [arxitektura](docs/ARCHITECTURE.md), [yol xəritəsi](docs/ROADMAP.md).

## 1. Məqsəd

İstifadəçi app-in daxili brauzerində sayt və komiks (manqa, manhwa, manhua, webtoon və bu tərzdə olanlar) oxuyur. Mətn sürüşdürdükcə fasiləsiz tərcümə olunur, səhifənin və komiksin dizaynı qorunur.

## 2. İstəklər

### Mütləq
- Sürüşdürəndə tərcümə mətnlə birlikdə hərəkət edir, geri qalmır.
- Növbəti hissə istifadəçi ora çatmadan tərcümə olunur.
- Bütün komiks növlərində orijinal yazı silinir, tərcümə balonun içinə yazılır, rəsm pozulmur.
- Tam pulsuz: ödənişli API və server yoxdur.
- Tərcümə telefonun özündə gedir. Model yükləndikdən sonra tərcümə üçün internet lazım deyil.
- Dillər: türk, ingilis, ispan, yapon, çin.
- İstifadəçi mənbə və hədəf dili özü seçir, istənilən istiqamətdə. Mənbə üçün "Avtomatik tanı" seçimi də var.

### Sonra
- Hy-MT2 1.8B, istifadəçi seçimi kimi.
- Başqa app-lərin üstündə işləyən overlay rejimi.

### Hələlik yoxdur
- Hesab, server, ödəniş sistemi, iOS, Azərbaycan dili.

## 3. Qərarlar

| Mövzu | Qərar | Status |
|---|---|---|
| İlk tərcümə mühərriki | ML Kit | təsdiqlənib |
| İkinci mühərrik | Hy-MT2 1.8B, seçim kimi | təsdiqlənib |
| Ad | Honya | developer seçib, hüquqi yoxlama qalır (bax: Risklər) |
| Büdcə | yalnız pulsuz variantlar | təsdiqlənib |
| Dil istiqaməti | istifadəçi seçir (5 dil, hər istiqamətdə) | təsdiqlənib |
| Əsas rejim | daxili brauzer, overlay sonra | developer brauzerlə davam edir |
| Brauzer mühərriki | Android WebView, ehtiyat GeckoView | tövsiyə |

## 4. Texnologiya

| Hissə | Seçim |
|---|---|
| Dil və UI | Kotlin, Jetpack Compose |
| Brauzer | WebView + səhifəyə əlavə olunan JavaScript |
| Tərcümə | ML Kit Translation |
| Dil tanıma | ML Kit Language Identification |
| OCR | ML Kit Text Recognition v2 + PP-OCRv6 small (ONNX Runtime), istifadəçi seçir |
| Cache | RAM + Room |
| Sonrakı model | Hy-MT2 1.8B, llama.cpp |

Tərcümə və OCR ümumi interfeys arxasında olur: `Translator`, `TextRecognizer`. Brauzer də `BrowserEngine` arxasındadır ki, GeckoView-a keçid mümkün qalsın. Hy-MT2 əlavə ediləndə brauzer və komiks kodu dəyişmir.

## 5. İş axını

**Adi mətn**
1. JavaScript səhifədəki mətn hissələrini tapır.
2. Ekranda görünən hissə birinci, 2-3 ekran aşağısı ikinci növbəyə düşür.
3. Cache yoxlanır, yoxdursa ML Kit tərcümə edir.
4. Mətn səhifənin öz içində dəyişdirilir. Şrift və düzülüş qalır.
5. Səhifəyə sonradan yüklənən mətn də izlənir.

**Komiks (manqa, manhwa, manhua, webtoon)**
1. Səhifədəki böyük şəkillər tapılır, ekrana yaxın olanlar növbəyə düşür.
2. OCR yazını və yerini tapır.
3. Sətirlər balona görə birləşdirilir.
4. Orijinal yazı fon rəngi ilə örtülür.
5. Tərcümə balona sığan ölçüdə yazılır, şəkil əvəzlənir.

## 6. Mərhələlər

### Mərhələ 1: Brauzer və mətn tərcüməsi
- Ünvan sətri, geri/irəli, yeniləmə, mənbə/hədəf dil seçimi, dil modellərini yükləmə.
- Qabaqcadan tərcümə, yaddaşda cache, orijinal/tərcümə düyməsi.
- **Keçid şərti:** 10 fərqli saytda adi sürətlə sürüşdürəndə yeni mətn ekrana tərcümə olunmuş gəlir, sürüşmə donmur.

### Mərhələ 2: Komikslər
İki oxuma forması dəstəklənir:
- **Səhifəli** (manqa, klassik komiks): ayrı səhifələr, yapon dilində çox vaxt şaquli yazı.
- **Uzun zolaq** (webtoon, manhwa, manhua): aşağı sürüşən, parçalara bölünmüş uzun rəngli şəkillər, üfüqi yazı.

İşlər:
- Əvvəl OCR sınağı: hər formadan 20 real səhifə/parça.
- Balon birləşdirmə, yazını silmə, tərcüməni sığdırma. Rəngli və şəffaf balonlar da daxil.
- Uzun zolaqda iki şəkil parçasının arasında kəsilən balonu bütöv oxumaq.
- Sürüşdürdükcə yüklənən şəkilləri qabaqcadan emal etmək, yaddaşı aşmamaq üçün uzun şəkli hissə-hissə açmaq.
- Bir səhnədəki balonları oxuma sırası ilə düzmək: manqa sağdan sola, webtoon yuxarıdan aşağı.
- **Keçid şərti:** hər iki formada balonların ən azı 90%-i düzgün tapılır, hissə istifadəçi çatmadan hazır olur.
- ML Kit OCR keçməsə: manga-ocr və ya PaddleOCR yoxlanır.

#### OCR sınağının nəticəsi (2026-12-22, emulyator, ML Kit)

15 real səhifə (6 manqa, 9 Pepper&Carrot, CC BY 4.0) və 1 sintetik şaquli yapon səhifəsi.

- **İngiliscə manqa:** gözlə tutuşdurulan 3 səhifədə 24 mətn yerinin 24-ü tapıldı. Hərf səhvləri var ("IS" -> "1S", "HUH?!" -> "HUHZ!").
- **Yapon və çin, üfüqi:** yazıların çoxu düzgün, tək-tək işarə səhvləri var.
- **Yapon, şaquli (sintetik):** oxunur, amma sətirlərin təxminən üçdə birində səhv var; furiqana ayrıca sətir kimi gəlir.
- **Sürət:** səhifəyə 0.5-3.5 san, ilk səhifə 12.6 san (model yüklənməsi).
- **Qərar:** ML Kit OCR ilə davam. Real şaquli yapon səhifəsi əldə olunanda yenidən yoxlanmalıdır.

Koddan tələb olunanlar:
- Bir balon bəzən 2-3 bloka bölünür: yaxın blokları birləşdirmək.
- Tam böyük hərfli mətni tərcümədən əvvəl adi yazıya çevirmək, sətir sonu tirelərini birləşdirmək.
- İmza, geyim yazısı və səs effektlərini süzmək.
- Şəkillər başqa domendən gəlir: səhifə skripti pikselləri oxuya bilmir, şəkli app özü almalıdır.
- OCR modelini brauzer açılanda əvvəlcədən yükləmək.

#### Vəziyyət: 0.2.0 (2026-12-22)

Hazırdır: şəkilləri tapma və qabaqcadan emal, balon birləşdirmə, yazını silmə, tərcüməni yerləşdirmə, uzun zolaqlar, iki parça arasında kəsilən balonlar, şaquli yapon yazısı, "Komiksləri tərcümə et" ayarı.

Emulyatorda yoxlanıb: developerin manqa saytı (fəsil 1 və 100), Pepper&Carrot uzun zolaq və kəsilmiş parçalar, sintetik şaquli yapon səhifəsi. Bir hissə 0.7-1 san.

Qalır:
- Rəsm üstündəki (balonsuz) yazı tez-tez səhv oxunur.
- Tək sözlü qışqırıqlar və stilizə yazılar bəzən tərcümə olunmur.
- Tərcümə bəzən balon kənarına çox yaxın düşür və ya kiçik çıxır.
- `canvas`-da çəkən və şəkli qoruyan saytlar yoxlanmayıb.
- Real telefon, real webtoon saytı, çin dilli komiks yoxlanmayıb.
- "Balonların 90%-i" keçid şərti ölçülməyib.

### Mərhələ 3: Rahatlıq
- Tablar, əlfəcin, tarixçə, daimi cache.
- Batareya və yaddaş ölçmələri, zəif telefon testi.

### Mərhələ 4: Hy-MT2 seçimi
- Ayarlarda "Yüksək keyfiyyət" seçimi, təxminən 440 MB ayrıca yükləmə.
- Kontekst və ad lüğəti.
- ML Kit tərcüməni dərhal göstərir, Hy-MT2 növbəti hissələri fonda yaxşılaşdırır.
- **Keçid şərti:** orta səviyyəli telefonda istifadəyə yararlı sürət. Zəif telefonda seçim gizlədilir.

### Mərhələ 5: Buraxılış
- Məxfilik siyasəti, Play Store materialları, qapalı test.

### Sonra
- Overlay rejimi.

## Qayıdılacaq məsələlər

İstifadəçi ilə razılaşdırılıb: indi edilmir, sonra qayıdılır.

1. **Koreya dili.** Orijinal manhwa və webtoon üçün lazımdır. ML Kit həm OCR-də, həm tərcümədə dəstəkləyir. Hələ əlavə edilməyib.
2. **Zəif tərcümə (məna, kontekst).** 0.1.1-də linkli cümlələr bütöv tərcümə olunur. Qalan səbəb ML Kit-in özüdür: hər cümləni ayrıca və ingilis dili üzərindən çevirir. Növbəti addım: telefonda zəif çıxan cümlələri toplamaq, sonra həlli seçmək. Hy-MT2 yalnız developerin açıq təsdiqi ilə.

3. **Komiks fontunun stili.** Orijinala oxşar pulsuz fontlar, qalınlıq, əyrilik. İstifadəçi təxirə salıb.

### Hazırkı prioritet (telefon testindən sonra)

1. **Fərqli fontlu yazı səhv oxunur və ya tutulmur.** Namizədlər (hamısı Apache-2.0): PP-OCRv6 small (20.4 MB), en_PP-OCRv5_mobile (7.5 MB), comic-text-and-bubble-detector (42.9M parametr, balon və balonsuz yazını tapır). manga-ocr (~400 MB) və PaddleOCR-VL-For-Manga (1B parametr) yapon dili üçündür. comic-text-detector GPL-3.0 olduğu üçün götürülmür.
2. **Məna və kontekst.** Namizədlər (Apache-2.0): Hy-MT2 1.8B (Q4 1.13 GB, 2-bit 601 MB, 1.25-bit 462 MB) və Hy-MT3 1.8B (Q4 1.35 GB, 102 dil). 1.25-bit llama.cpp PR #22836-nı tələb edir, baxılan nüsxədə hələ açıq idi.

#### Müqayisə sınağının nəticəsi (2026-12-22, kompüter və emulyator)

OCR, 45 səhifə. Düzgün oxunan: Pepper&Carrot 2246 söz: ML Kit 87.3%, PP-OCRv6 small 92.7%. Berserk 76 yazı yeri: 84% / 88%, ikisi birlikdə 96%. İstifadəçinin manqası 24 yer: 88% / 96%, birlikdə 24/24. PP-OCRv6 modelləri cəmi 31 MB.

Tərcümə (en-tr), 159 balon insan tərcüməsi ilə, chrF++: ML Kit 38.7, Hy-MT2 39.9, Hy-MT3 42.6. Gizli əl qiymətləndirməsi, 52 balon (yaxşı / qismən / səhv): ML Kit 18/14/20, Hy-MT2 30/19/3, Hy-MT3 33/16/3.

Kontekst rejimi (əvvəlki balonlar fon kimi) kömək etmədi: Hy-MT3 215 cavabın 62-də tapşırığı cavaba qatdı, Hy-MT2-də artım olmadı.

Kompüter CPU-su, 4 axın: Hy-MT2 1.7 san/balon, 1.4 GB RAM; Hy-MT3 2.3 san/balon, 1.5 GB RAM. Telefonda ölçülməyib.

**İkinci tərcümə sınağı: bütün səhifəni birdən tərcümə.** chrF++ (159 balon): ML Kit 38.7, jarqonu sadələşdirib cümlə birləşdirən ML Kit 35.7, Hy-MT3 balon-balon 42.6, Hy-MT3 səhifə 41.8, Hy-MT2 balon-balon 39.9, Hy-MT2 səhifə 40.5. Gizli əl qiyməti, 27 balon, sərbəst manqa (yaxşı/qismən/səhv): ML Kit 11/8/8, yaxşılaşdırılmış ML Kit 12/8/7, Hy-MT3 balon 16/9/2, Hy-MT3 səhifə 16/10/1, Hy-MT2 səhifə 18/6/3. Nəticə: qazanc modelin özündəndir, səhifə rejimi kiçik modeldə az kömək edir. Şəkillər: `muqayise/`.

Şəkillərdə görünən Honya qüsurları (hələ düzəldilməyib): yapon lövhəsi ingilis yazısı sayılıb pis çəkilir; arayazı çərçivəsinin kənarı bəzən silinir; uzun söz hələ bölünə bilir ("KULLAN IYORSANIZ"); balonun bir sətri bəzən ingiliscə qalır; "IS" bəzən "1S" oxunur.

**0.3.0-da qoşulub:** PP-OCRv6 small. Ayarlarda oxuyucu seçimi: ikisi birlikdə (defolt), yalnız ML Kit, yalnız PP-OCRv6. Birləşdirmə qaydası `Readings.kt`-dadır, 30 səhifədə ölçülüb: Pepper&Carrot 94.2%, Berserk 69/76, developerin manqası 24/24. Emulyatorda bir səhifə: birlikdə 2.1-4.2 san, PP-OCRv6 1.8-3.9 san, ML Kit 0.9-2.6 san.

Təklif: OCR-də PP-OCRv6 + ML Kit birlikdə (edildi); tərcümədə ML Kit dərhal, Hy-MT3 seçim kimi fonda. App-ə inteqrasiya yalnız developerin ayrıca təsdiqi ilə.

### Hy-MT3 inteqrasiyası

**Mərhələ A (0.4.0, təsdiqlənib):** llama.cpp v1.2.0 app-in içində, model Ayarlardan yüklənir (1.35 GB, SHA-256 yoxlanır), 5 dəqiqəlik sürət, temperatur və batareya sınağı. Tərcüməni hələ ML Kit edir. Mühərrik kompüterdə real modellə yoxlanıb. Telefonda və emulyatorda yoxlanmayıb.

**Sıra:** developer əvvəl öz telefonunda (Galaxy S25+) yoxlayır. Emulyator yalnız onun təsdiqindən sonra.

**Mərhələ B (0.5.0, developer istədi):** Ayarlarda "Çeviri sistemi": ML Kit (defolt) və Hy-MT3. Seçilən sistem həm səhifə mətnini, həm komiksləri tərcümə edir, komikslər növbədə öndədir. Hy-MT3 dil paketi istəmir. Batareya 45 °C olanda, Android ciddi qızma bildirəndə və ya şarjsız batareya 15%-ə düşəndə dincəlir, yerinə ML Kit işləyir və brauzerdə bu yazılır. App fona keçəndə model yaddaşdan çıxır. Telefonda yoxlanmayıb.

**Tərcümə xətti (0.5.0):** brauzerin altında, soldan sağa dolur. Səhifə öz mətnlərini və şəkil hissələrini sayır (bir şəkil hissəsi 20 mətn qədər), şəkil daxilində balon-balon irəliləyir. Modeldən asılı deyil. Komiks şəkilləri artıq sürüşdürmədən, yaxından uzağa, bütün səhifə boyu tərcümə olunur. Mətn yalnız ekrana yaxınlaşanda tərcümə olunur və onda sayılır. Saytın hələ yükləmədiyi şəkillər sayılmır.

**0.5.1:** sürət sınağı başlayanda pəncərə görünməz qalıb ekranı bağlayırdı, sınağı dayandırmaq isə "model cavab vermədi" kimi yazılırdı. İkisi də düzəldi. Telefonda yoxlanmayıb.

**0.5.2:** yarıda kəsilən sürət sınağı ölçdüyünü və səbəbini göstərir. Android app-i bağlasa, son ölçü və bağlanma səbəbi növbəti açılışda görünür. İlk real cəhddə (S25+) sınaq başladı, 31 °C-də idi, sonra nəticəsiz başlanğıc ekranına qayıtdı; səbəbi hələ məlum deyil.

**Sürət (0.5.2, Galaxy S25+, ölçülüb):** balon 1.35 s, 10 balonluq səhifə 12.5 s, qızmadan yavaşlama yoxdur (38.3 °C), 5 dəqiqəyə 116 mAh, yaddaş 2.8 GB. Nüvə: 2 = 1.72 s, 4 = 0.95 s, 6 = 0.88 s.

**0.5.3 (sınaqda):** təlimat hər balonda yenidən oxunmur (kompüterdə 1.02 s-dən 0.77 s-yə). Növbəti şəkil cari şəkil tərcümə olunarkən yüklənib oxunur. Ən sürətli 2 nüvə developerin qərarı ilə işlədilmir. Geri qayıtma nöqtəsi: `7a9e4ed` (0.5.2). Telefonda ölçülməyib.

**Gemini (0.6.0, telefonda yoxlanmayıb):** üçüncü tərcümə sistemi, yalnız komikslər. Səhifənin balonları oxu sırası ilə bir JSON sorğusunda gedir, əvvəlki səhifənin son 5 balonu kontekst kimi əlavə olunur. Model sırası: `gemini-3.5-flash-lite`, `gemini-3.1-flash-lite`, sonra ML Kit. Sayt mətnini ML Kit tərcümə edir. Açar: `local.properties` faylında `gemini.api.key` (Git-ə düşmür, amma APK-dan oxuna bilər) və ya Ayarlarda şifrəli. Oxu sırası panelləri ağ aralıqlarla tapır, istiqamət Ayarlarda seçilir. Sonraya: adlar siyahısı, 25-50 balonluq qruplar, modellərin müqayisəsi.

**Gemini sürəti (0.7.0, telefonda yoxlanmayıb):** 10 ardıcıl səhifə, kompüterdə, oxuma şərti 1 s/səhifə. Köhnə üsul (səhifə-səhifə, `3.5-flash-lite`, "low"): 50-70 s. Yeni üsul: 13.6-14.4 s. Yeni üsul: ilk 2 səhifə və ekrandakı tək, sonrakılar 3-lük qrup, 2 paralel sorğu, "minimal" düşünmə, axınla cavab. Sıra: `3.1-flash-lite`, `3.5-flash-lite`, `gemini-helium`; 1.5 s-də balon gəlməsə növbəti modelə də göndərilir, yarıda 3 s susan modelin qalanı başqasına keçir. Ayarlarda model seçimi, defolt "Honya standart". Açıq qalan: adlar siyahısı (Carrot/Havuç qarışır), rəsm üstündəki yazının silinməsi.

**Sıra və fon (0.8.0, telefonda yoxlanmayıb):** şəkillərin yüklənməsi `document`-dən dinlənir (`window`-a bu xəbər gəlmir, ona görə ilk səhifələr gec tapılırdı). Oxuma növbəsi (`TurnQueue`) ekrandakını, sonra yuxarıdakını önə alır, sürüşdürəndə yenilənir; yükləmələr paraleldir. Rəsm üstündəki yazıda yalnız hərf və kontur silinir (`TextEraser`), altı ətrafdakı naxışla doldurulur (`Inpainter`). Yazının rəngi, konturu və əyriliyi orijinaldan götürülür. Gemini səs effektini, paltar yazısını və su nişanını `skip` ilə ayırır.

**0.10.3 (telefonda yoxlanmayıb):** bildirişlərin üstünlüyü bir yerdədir (`ui/Note.kt`). Paket gələndə yalnız boşluğu olan səhifələr yenidən soruşulur (`again`). WebView itəndə geri yolu `BackTrail` saxlayır.

**0.10.2 (telefonda yoxlanmayıb):** komiksin dili şəkillərin səsi ilə tapılır (`ComicLanguage`), `Readings.kt` söz itirmir. 30 səhifədə, saxlanmış xam oxunuşlarla ölçülüb. Berserk 76 yer: ML Kit 64, PP-OCRv6 65, Birlikdə 69-dan 73-ə. Pepper&Carrot 827 söz: 711 / 779 / 779, dəyişməyib. Səhv əlavə söz: 87 / 88 / 87, artmayıb. `LONE_LIMIT` (0.6) altında qalan 10 oxunuşun heç biri söz deyildi. Səhv yüklənən şəkil 6, 25 və 60 saniyədən sonra yenidən yoxlanır.

**0.10.0 (telefonda yoxlanmayıb):** "Oxumağa davam et" siyahısı (`history/`). Siqnal əsas səhifənin komiks şəkli sorğularıdır, `PageBridge` yalnız izləyir. Səhifə kodu sorğuya şəklin nisbətini, tərəqqi xəbərinə komiks hissələrinin sayını əlavə edir. Hədd: 3 fərqli dik (nisbət 1.2+) və ya bitişik şəkil, ya da cəmi uzunluğu eninin 6 misli. Komiks tərcüməsi və ya səhifə tərcüməsi sönülüdürsə, siqnal gəlmir və səhifə yazılmır. Hər şəkli ayrı ünvanda açan saytlar da yazılmır.

**Tarixçə üçün sonraya:** sevimlilər; qaldığı şəkildən davam etmək (piksel yox, neçənci şəkil kimi saxlanmalıdır); eyni manqanın bölümlərini bir sətirdə birləşdirmək və üz qabığı şəkilləri; tablar və reklam bloklayıcı.

**0.9.1 (telefonda yoxlanmayıb):** yeni logo vektor ikon kimi, rənglər logodan (bənövşəyi, mərcan; firuzəyi yalnız logoda).

**0.9.0 (telefonda yoxlanmayıb):** Material Expressive dizaynı (Material 3 1.5.0), tema və tətbiq dili seçimi, `values-az`. Alt panel əvəzinə üzən panel, app başlanğıc səhifəsi ilə açılır. Android 13+ dili özü saxlayır (`LocaleManager`), köhnələrdə `AppLocale`.

**0.8.3 (telefonda yoxlanmayıb):** standart sıra `3.1-flash-lite`, `3.5-flash-lite`, `gemini-helium` (Helium-un gündə 20 pulsuz sorğusu var, Flash-Lite-ların 500). Dəqiqəlik limit modelə görədir: 14 və 4. Gündəlik limit model siyahısında yazılır.

**0.8.2 (telefonda yoxlanmayıb):** açılmayan səhifə üçün app-in öz mesajı (`PageFailure`). Dəqiqəlik və günlük Gemini limiti ayrı bildirilir.

**Sonraya saxlanıldı, Gemini-yə göndərmə üsulu:** developerin fikri bölümün mətnini sıra ilə bir sorğuda göndərməkdir (az sorğu, bütöv kontekst). Zəif yeri: 20 səhifənin hamısı oxunana qədər ilk balon təxminən 21 s gözləyər. Təklif olunan orta yol: 1-ci səhifə tək, sonra böyüyən qruplar (3, sonra 5-6 səhifə), hər sorğuya son 5 balon əvəzinə bölümün indiyə qədərki bütün mətni və tərcüməsi. Əvvəl kompüterdə indiki üsulla müqayisə edilməlidir: ilk balon, 10 səhifə, sorğu sayı, adların sabitliyi, uzun kontekstin sürətə təsiri. Kontekst üçün ideya: ən çox son 100 balon, Gemini səhifəni rədd etsə, kontekstsiz təkrar. Developer hələlik saxlayıb, göndərmə üsulu dəyişmir.

**Tərcümə sisteminin zəif yerləri (24 dekabr 2026, developer gələcəkdə qayıdacaq, təsdiqsiz başlama):**

1. **Kontekst qısadır:** Gemini-yə əvvəlki səhifədən cəmi 5 balon gedir. Ad və üslub bölüm boyu dəyişə bilər. Mümkün yol yuxarıdakı qeyddədir.
2. **Oxuma növbəlidir:** şəkillər bir-bir oxunur (`TurnQueue`), Gemini nə qədər tez olsa da, bunu gözləyir.
3. **Yaddaş müvəqqətidir:** tərcümələr yalnız RAM-dadır (`ComicTranslator.done`, 60 hissə). App bağlananda itir, bölüm yenidən göndərilir.
4. **Telefonda Gemini sürəti ölçülməyib:** 10 səhifə üçün 13.6-14.4 s kompüterdəndir, oxuma şərti 1 s/səhifə götürülüb.

**Müzakirədə:** manqa modu, balonların oxu sırası və əvvəlki balonların kontekst kimi verilməsi, əvvəl ML Kit sonra Hy-MT3.

**Yeni model əlavə etmək:** `TranslatorChoice`-a sətir, `TextTranslator` sinfi, `Translators.pick`, Ayarlarda sətir.

## 7. Risklər

| Risk | Həll |
|---|---|
| ML Kit ingilis dili üzərindən tərcümə edir, yapon-türk məna itirir | cümləni bütöv göndərmək, sonra Hy-MT2 |
| ML Kit OCR şaquli manqa yazısını zəif oxuya bilər | mərhələ 2-nin əvvəlində sınaq |
| Bəzi saytlar şəkli canvas-da çəkir və ya qoruyur | sayt üzrə həll, sonra GeckoView |
| Google ilə giriş WebView-da bloklanır | belə saytlar dəstəklənmir |
| 440 MB-lıq Hy-MT2 llama.cpp-də xüsusi əlavə (PR #22836) istəyir | mərhələ 4-dən əvvəl vəziyyətini yoxlamaq |
| Ad toqquşması: axtarışda "honya" adlı ranobe tərcümə aləti çıxıb (təsdiqlənməyib), ABŞ-da HONYA əmtəə nişanı müraciəti olub (№ 90664656, hazırkı statusu məlum deyil) | buraxılışdan əvvəl adı dəqiqləşdirmək və ya fərqləndirici söz əlavə etmək |
| Çox sürətli sürüşdürmə | qısa müddət orijinal görünür, görünən hissə önə keçir |

## 8. Lazım olanlar

- Test üçün real Android telefon.
- Kompüterdə Android Studio.
- Sınaq üçün sayt siyahısı: manqa, manhwa, webtoon.

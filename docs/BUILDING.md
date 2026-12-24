<img src="images/header-building.svg" width="100%" alt="">

# Qurma bələdçisi

[← Hoonya](../README.md) &nbsp;|&nbsp; **Azərbaycanca** · [English](BUILDING.en.md)

**Bu sənəddə:** [Tələblər](#tələblər) · [Android Studio](#android-studio-ilə) · [Komanda sətri](#komanda-sətri-ilə) · [Gemini açarı](#gemini-açarı) · [Testlər](#testlər) · [Buraxılış](#buraxılış)

## Tələblər

| Alət | Versiya |
|---|---|
| Android Studio | AGP 9.4.0-ı dəstəkləyən buraxılış |
| Android SDK | 37 |
| NDK | 27.2.12479018 |
| CMake | 3.22.1 |

Gradle 9.8.0 layihə ilə gəlir. NDK və CMake **SDK Manager > SDK Tools** bölməsindən quraşdırılır.

> [!IMPORTANT]
> AGP versiyasını Studio-nun dəstəklədiyindən yuxarı qaldırma, layihə açılmayacaq.

## Android Studio ilə

1. Layihə qovluğunu aç və sinxronizasiyanın bitməsini gözlə.
2. Telefonda **USB debugging** aç və telefonu qoş.
3. **Run** düyməsinə bas.

İlk yığma uzun çəkir, çünki llama.cpp mənbədən tərtib olunur.

## Komanda sətri ilə

Windows, PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

macOS və Linux:

```bash
./gradlew assembleDebug
```

Java tapılmasa, `JAVA_HOME` dəyişənini Android Studio-nun içindəki `jbr` qovluğuna yönəlt.

APK-lar `app/build/outputs/apk/debug/` qovluğuna düşür:

| Fayl | Cihaz |
|---|---|
| `app-arm64-v8a-debug.apk` | müasir telefonların çoxu |
| `app-armeabi-v7a-debug.apk` | köhnə 32-bit telefonlar, Hy-MT3 yoxdur |
| `app-x86_64-debug.apk` | emulyator |

Yeni versiyanı köhnənin üstünə quraşdır. App-i silsən, ayarlar və yüklənmiş model də silinir.

## Gemini açarı

Açar olmadan da layihə yığılır və işləyir, sadəcə Gemini seçiləndə açar istənir. Açarı app-in Ayarlarında yazmaq tövsiyə olunur.

Yalnız öz telefonun üçün yığırsansa, layihənin kökündəki `local.properties` faylına da yaza bilərsən:

```properties
gemini.api.key=BURAYA_ÖZ_AÇARIN
```

> [!WARNING]
> Bu açar APK-nın içindən çıxarıla bilər. Belə APK-nı heç kimə vermə. Paylaşmaq üçün sətri boş qoy və yenidən yığ.

## Testlər

Kotlin testləri:

```powershell
.\gradlew.bat testDebugUnitTest
```

Link yerləşdirmə testləri, Node.js lazımdır:

```powershell
node --test app/src/test/js/links.test.mjs app/src/test/js/comics.test.mjs
```

<details>
<summary><b>Hər test nəyi yoxlayır</b></summary>

| Test | Nəyi yoxlayır |
|---|---|
| `AddressTest` | ünvan sətri: sayt, yoxsa axtarış |
| `BalloonsTest` | sətirlərin balonlara yığılması |
| `ReadingsTest` | iki mətn oxuyucusunun birləşdirilməsi |
| `ReadingOrderTest` | panellər və oxu sırası |
| `TurnQueueTest` | oxuma növbəsi |
| `TextEraserTest` | hərflərin rəsmdən silinməsi |
| `TranslateTest` | dillər və mətnin bölünməsi |
| `EngineTest` | Hy-MT3-ün dincəlmə və ləğv qaydaları |
| `GeminiTest` | sorğu, cavab, qruplar və ehtiyat modellər |
| `ProgressTest` | tərəqqi xətti |
| `PageFailureTest` | səhifənin açılmama səbəbi |
| `ComicLanguageTest` | komiksin dilinin tapılması |
| `NoteTest` | hansı mesajın göstərilməsi, dayanan səhifədən geri yol |
| `ReadingTest` | oxuma siyahısına nə düşür |
| `StringsTest` | üç menyu dilində mətnlərin eyni olması |

</details>

Testlər real Gemini sorğusu göndərmir. Ekranlar və real saytlar telefonda əllə yoxlanır.

## Mühərriki kompüterdə yoxlamaq

`app/src/main/cpp` qovluğu Android-dən kənarda yığılanda `engine-check` proqramını verir. O, Hy-MT3-ü telefonsuz sınamaq üçündür:

```text
engine-check <model.gguf> <mətn faylı>
```

## Buraxılış

- `app/build.gradle.kts` faylında `versionCode` hər APK-da artmalıdır, yoxsa köhnənin üstünə quraşdırılmır.
- Release imzası hələ qurulmayıb.
- İmza açarları, `local.properties` və APK-lar Git-ə əlavə olunmur, `.gitignore` onları kənarda saxlayır.

---

← [Ölçmələr](BENCHMARKS.md) &nbsp;|&nbsp; [Bütün sənədlər](../README.md#sənədlər) &nbsp;|&nbsp; [Yol xəritəsi](ROADMAP.md) →

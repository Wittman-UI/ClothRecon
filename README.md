# ClothRecon

Android alkalmazás (Kotlin, Jetpack Compose, Material 3). A felhasználó **egyetlen bemenetet** ad meg, és az
alkalmazás előkészíti az elemzéshez. A bemenet a következők egyike:

| Mód | Mit tett a felhasználó | Mit kapsz |
|-----|------------------------|-----------|
| **Fotó** | képet választott a galériából, vagy kamerával fotózott | egy képfájl az alkalmazás gyorsítótárában (cache) |
| **Videó** | videót választott, és a csúszkával kiválasztott egy képkockát | a kiválasztott képkocka képként (és maga a videófájl) |
| **Link** | linket illesztett be, vagy egy TikTok / Instagram videót megosztott az alkalmazásnak | a link `String`-ként |

A módok kölcsönösen kizárják egymást: az egyik kiválasztása eltávolítja a többit. Ha a felhasználó nyomva tartja a
fő gombot, az alkalmazás "elemzés" állapotba lép. **Ez az állapot jelenleg egy hamis, 6 másodperces időzítőt futtat.
A te feladatod, hogy ezt az időzítőt lecseréld a valódi elemzésre** (lásd
[Hová kerül az elemzés](#hová-kerül-az-elemzés)).

---

## Első lépések

1. Nyisd meg a projektet Android Studióban, és várd meg a Gradle szinkronizálást.
2. Futtasd **valódi eszközön** (a kamerát és a megosztást sokkal egyszerűbb így tesztelni).
3. A teljesítményt **release** buildben mérd, ne debugban (a Compose debugban többszörösen lassabb).

Csomag: `com.wit.clothrecon`. Minden kód itt van: `app/src/main/java/com/wit/clothrecon/`.
Könyvtárak (a pontos verziók az `app/build.gradle.kts` fájlban): Compose + Material 3, CameraX, Coil (képmegjelenítés),
Lottie (töltő pöttyök), AndroidX core-splashscreen.

**Hálózati kód még nincs.** Amikor szükséged lesz rá, add hozzá az `INTERNET` engedélyt az `AndroidManifest.xml`-hez.

---

## Projekttérkép

| Fájl | Mi van benne |
|------|--------------|
| `PhotoViewModel.kt` | **Az adatréteg. Itt kezdd.** Tárolja az aktuális fotót / videót / linket, lemezre menti őket, kinyeri a videó képkockáit, és ez adja a bitmapeket. |
| `MainActivity.kt` | Az activity és a teljes felület: `UploadScreen`, az alsó gomb (`ActionBar`), a fotókeret húzással törléssel, a kamera, a videócsúszka. |
| `AppIcons.kt` | Két kis vektoros ikon (szándékosan nem a nagy ikonkönyvtárból, hogy kicsi maradjon az alkalmazás). |
| `res/` | Splash animáció, indítóikon, megosztási ikon. Ezekhez nem kell nyúlnod. |

### `PhotoViewModel.kt`

A felület által olvasott állapot (mind Compose állapot):

| Tulajdonság | Jelentés |
|-------------|----------|
| `photo: PickedPhoto?` | Az aktuális kép. Videónál ez a **kiválasztott képkocka**. Tartalma: `uri`, `width`, `height` (a forgatással már korrigálva) és `mode`. |
| `video: PickedVideo?` | A kiválasztott videó (`uri`, `durationMs`), vagy `null`. |
| `link: String` | A link mező szövege. |
| `scrubFraction`, `scrubPreview` | A videócsúszka állása és a lebegő előnézeti buborék. Csak a felületé. |

Műveletek: `onMediaPicked(uri)`, `onPhotoPicked(uri)`, `onLinkChanged(text)`, `clearMedia()`, `onScrub(...)`, `onScrubFinished()`.

A `PickedPhoto.mode` értéke `FrameMode.Portrait` (9:16), `Square` (1:1) vagy `Landscape` (16:9). Ez a három közül a
kép valódi arányához legközelebbi. **A felület csak megjelenítéskor vágja erre az arányra a képet. A lemezen semmi sincs levágva.**

### `MainActivity.kt`

| Elem | Feladata |
|------|----------|
| `MainActivity` | Belépési pont. Beolvassa a megosztott linkeket (`handleShareIntent`), és addig tartja a splasht, amíg az animáció lefut. |
| `UploadScreen` | A képernyő. Ez kezeli a választót, a kameraengedélyt, és a szabályokat arról, hogy mikor mi változhat. |
| `ActionBar` + `ActionState` | Az alsó gomb: koppintás = feltöltés, **nyomva tartás = elemzés**, balra húzás = kamera. Az `ActionState` a közös jelzők halmaza (`analyzing`, `holdMode`, `cameraMode`, `locked`, ...). |
| `PhotoArea` / `FramedPhoto` | A fotót vagy az élő kamerát mutatja. A `FramedPhoto` kezeli a húzással törlést is. |
| `VideoControls` / `ScrubBubble` | A csúszka és a lebegő előnézet videókhoz. |
| `LinkField` | A szövegmező beillesztés / törlés gombbal. |

---

## A fotó (keretezés nélkül) elérése elemzéshez

Mindkét függvény `suspend` (a dekódolást a főszálon kívül végzik), és `null`-t adnak vissza, ha nincs kép:

```kotlin
// A teljes kép, vágás nélkül, a forgatás már alkalmazva. EZ a "keretezetlen" fotó.
val original: Bitmap? = viewModel.loadOriginalBitmap(maxSide = 2048)

// Amit a felhasználó a keretben lát: ugyanez a kép középre vágva 9:16, 1:1 vagy 16:9 arányra.
val framed: Bitmap? = viewModel.loadFramedBitmap(maxSide = 2048)
```

- A **`maxSide`** egy lekicsinyítési cél. A kép sosem lesz felnagyítva, a leghosszabb oldala `maxSide` és
  `2 * maxSide` közé esik. Valódi, teljes felbontáshoz add meg az `Int.MAX_VALUE` értéket. A nagy fotók ilyenkor sok
  memóriát használnak, ezért teljes minőséghez inkább az alábbi fájlfeltöltést válaszd.
- **Maga a fájl**: a `viewModel.photo?.uri?.path` egy valódi fájl az alkalmazás gyorsítótárában. Közvetlenül feltöltheted,
  dekódolás nélkül. Vedd figyelembe, hogy EXIF forgatást még tartalmazhat. A `photo.width` / `photo.height` ezt már
  korrigálja, és a `loadOriginalBitmap` is alkalmazza.
- Galériából választott fotó: a gyorsítótárban lévő fájl bájtról bájtra másolata annak, amit a felhasználó választott.
- Kamerás fotó: CameraX által készített JPEG (16:9 szenzorkép, álló tájolással mentve).
- Videó: a gyorsítótárban lévő fájl a **kiválasztott képkocka a videó teljes felbontásán** (JPEG, 95-ös minőség), nem a
  csúszka kis előnézete. Maga a videófájl a `viewModel.video?.uri`.
- Link mód: a `photo` értéke `null`, a bemenet a `viewModel.link`. Az appok csak a **linket** osztják meg, a videófájlt
  soha, ezért a videó feloldása vagy letöltése a linkből backend feladat.

### Hol vannak a fájlok

A `cacheDir/uploads/` mappa **egyszerre egy** feltöltést tárol (`photo_*`, `video_*`, `frame_*.jpg`). Egy új választás
lecseréli a régi fájlt. Az aktuális állapotot az alkalmazás újraindítás után is megjegyzi (SharedPreferences, `upload_cache`).
Az Android kevés tárhelynél törölheti a gyorsítótár mappákat. Ilyenkor a fotó egyszerűen eltűnik a következő indításkor,
a link (ha volt) viszont visszatöltődik.

---

## Hová kerül az elemzés

A `MainActivity.kt`-ben, az `ActionBar`-on belül a nyomva tartás így zajlik: 200 ms nyomás, a sáv visszahúzódik (400 ms),
a sáv megtelik (1200 ms), majd `state.analyzing = true`. Keresd a fájlban ezt:

```
// TODO: replace with the real analysis
```

Jelenleg csak egy `delay(6000)` van ott, utána a gomb visszaáll.

Amíg a `state.analyzing` igaz, a felület zárolja magát: a szövegmező, a csúszka, a húzással törlés, a feltöltés és a kamera
mind le van tiltva. **Amikor a munkád befejeződik (vagy hibára fut), be kell állítanod: `state.holdMode = false` és
`state.analyzing = false`, különben a gomb zárolva marad.**

Javasolt bekötés (még nincs megvalósítva, szabadon módosítható):

```kotlin
// 1. Az ActionBar kap egy új paramétert
onAnalyze: suspend () -> Unit

// 2. A nyomva tartás jobjában a delay(6000) blokk helyére
state.analyzing = true
haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
scope.launch {
    try { onAnalyze() }
    finally { state.holdMode = false; state.analyzing = false }
}

// 3. Az UploadScreen-ben add át
onAnalyze = { analyze(viewModel) }

// 4. A te függvényed
suspend fun analyze(vm: PhotoViewModel) {
    val bitmap = vm.loadOriginalBitmap()           // fotó vagy videóképkocka
    val link = vm.link.takeIf { it.isNotBlank() }  // link mód
    // itt hívd a backendet, aztán mutasd az eredményt
}
```

Garancia az elemzés indulásakor: vagy `photo != null`, **vagy** a `link` nem üres. Ha a felhasználó megváltoztatja a
tartalmat, mielőtt a nyomva tartás befejeződne, a nyomva tartás automatikusan megszakad, így soha nem elemzel olyat,
ami már nincs meg.

---

## Tudnivalók

- **Eredménynézet még nincs.** Az elemzés után az alkalmazás egyszerűen visszaáll normál állapotba. Az eredmény helye még nyitott kérdés.
- **Egy esetben a tartalom elemzés közben is megváltozhat:** egy másik alkalmazásból megosztott link elemzés közben
  lecseréli a tartalmat (az activity-n keresztül érkezik, nem a zárolt felületen). Ha a valódi elemzés elkészül, szakítsd
  meg, amikor a tartalom megváltozik.
- **Megosztás:** a manifestben van egy `.ShareTarget` nevű `activity-alias` (megosztott szöveget fogad, és saját ikonja van
  a megosztási menüben). Instagram vagy TikTok nélkül így tesztelheted:
  `adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "https://www.tiktok.com/@x/video/1" com.wit.clothrecon`
- **Splash:** az animált splash Android 12+ rendszeren működik, és 1200 ms hosszú. Ha megváltoztatod a hosszát, a
  `MainActivity.kt`-ben a `SPLASH_ANIMATION_MS` értékét és a `res/animator/` animátorait együtt módosítsd.
- **Videócsúszka:** az előnézeti képek a háttérben, a csúszka körül készülnek, és egy 40 MB-os memória-gyorsítótárban
  vannak. A végleges képkockát a csúszka elengedésekor mindig külön, teljes felbontásban nyeri ki az alkalmazás.

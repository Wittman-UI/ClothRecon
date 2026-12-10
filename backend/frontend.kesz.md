# Amit megírtam a frontendben

A `README.md` alapján dolgoztam, amit nekem írtál. **Csak azt írtam meg, amit ott
átadtál a backend oldalnak** — ebben a fájlban pontosan leírom, mit, hogy ne
kelljen diffeket olvasnod.

Amihez nem adtál felhatalmazást, ahhoz nem nyúltam: az
[`frontend.val.md`](frontend.val.md) fájlban van kérésként. **Két kivétel van, és
ezekről külön szólok**: a cleartext sort és az Android 17-es helyi hálózati
engedélyt tesztelés miatt hozzáadtam, mert nélkülük semmit nem tudtam volna
kipróbálni. Ezek a `frontend.val.md` A1. és A2. pontjai, és a te döntésed, hogy
így maradnak-e.

A backend szerződése (mit küldök, mit kapok) a [`frontend.md`](frontend.md)-ben
van.

---

## Összefoglalva

| Fájl | Mi történt | Miért nyúltam hozzá |
|---|---|---|
| `AndroidManifest.xml` | +1 sor: `INTERNET` engedély | A README-ben átadtad: *„Amikor szükséged lesz rá, add hozzá"* |
| `AndroidManifest.xml` | +1 sor: cleartext HTTP | **Ezt nem adtad át** — tesztelés miatt tettem bele, lásd `frontend.val.md` A1 |
| `AndroidManifest.xml` | +1 sor: `ACCESS_LOCAL_NETWORK` engedély | **Ezt nem adtad át** — Android 17 miatt kell, lásd `frontend.val.md` A2 |
| `Analysis.kt` | **új fájl**, ~150 sor | Új fájl, a tiédhez nem nyúl |
| `MainActivity.kt` | 3 hely, összesen ~35 sor | A README `// TODO: replace with the real analysis` helye, a javasolt bekötésed szerint |
| `MainActivity.kt` | +~25 sor: a helyi hálózati engedély kérése | **Ezt nem adtad át** — Android 17 miatt kell, lásd `frontend.val.md` A2 |

Semmi mást nem módosítottam. A `PhotoViewModel.kt`-hez és a `res/` mappához
egyáltalán nem nyúltam.

---

## 1. `AndroidManifest.xml`

Egy sor került a `CAMERA` engedély mellé:

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

És egy sor az `<application>` tagre, egy kommenttel együtt, ami megmondja, miért
van ott:

```xml
android:usesCleartextTraffic="true"
```

**Ezt tesztelés miatt írtam hozzá**, mert nélküle a platform már a kapcsolat előtt
eldobja a hívást, és nem tudtam volna kipróbálni az elemzést. Nem adtad át a
README-ben, ezért külön kiemelem: `frontend.val.md` A1 — ott le is írtam, mi a
szebb megoldás helyette.

Később még egy engedély került mellé, szintén kommenttel:

```xml
<uses-permission android:name="android.permission.ACCESS_LOCAL_NETWORK" />
```

**Ezt is tesztelés miatt írtam hozzá.** Az emulátorban Android 17 fut, és onnantól
egy app csak ezzel az engedéllyel érheti el a `10.0.2.2` címet. Nélküle a
rendszer csendben eldobja a kérést. A részletek és a `MainActivity.kt`-ban
hozzá írt kód: `frontend.val.md` A2.

---

## 2. `Analysis.kt` — új fájl

Ez a teljes hálózati rész. Itt van minden, ami a backenddel beszél, hogy a te
fájljaidban minél kevesebb változás legyen.

**Nem kell hozzá új Gradle függőség.** A platformban már meglévő
`HttpURLConnection`-re és `org.json`-ra épül, mert a `build.gradle.kts` a te
fájlod, és nem akartam dönteni helyetted HTTP library kérdésében. Ha szeretnél
rendes klienst, lásd `frontend.val.md` B3 — átírom.

Amit kívülről használni lehet belőle:

```kotlin
data class ClothingItem(val name: String, val score: Float)

sealed interface AnalysisResult {
    data class Success(val hasClothing: Boolean, val items: List<ClothingItem>) : AnalysisResult
    data class Failure(val message: String) : AnalysisResult
}

suspend fun analyzeImage(bitmap: Bitmap): AnalysisResult
suspend fun analyzeLink(link: String): AnalysisResult

const val ANALYSIS_MAX_SIDE = 1600
```

Három dolog, amit érdemes tudni róla:

- **Soha nem dob kivételt.** Minden hiba — hálózat, timeout, értelmezhetetlen
  válasz — `AnalysisResult.Failure`-ként jön vissza, benne egy mondat, ami
  azonnal megjeleníthető a felhasználónak.
- **A képet JPEG-be tömöríti** (`ANALYSIS_MAX_SIDE` = 1600 px leghosszabb oldal,
  90-es minőség), nem a cache-fájlt tölti fel. Ennek oka a HEIC, lásd
  `frontend.val.md` végén.
- **A timeout 30 másodperc**, mert a backend maga 20 másodpercet vár a Google
  Visionre, és a kliensnek ennél tovább kell várnia.

---

## 3. `MainActivity.kt` — három hely

### a) Az `ActionBar` kapott egy új paramétert

Pontosan úgy, ahogy a README javasolta:

```kotlin
private fun ActionBar(
    state: ActionState,
    canAnalyze: Boolean,
    onUpload: () -> Unit,
    onCamera: () -> Unit,
    onAnalyze: suspend () -> Unit     // <- ez az új
)
```

### b) A hamis időzítő helyére a valódi elemzés

A `// TODO: replace with the real analysis` helyén ez volt:

```kotlin
scope.launch {
    delay(6000.milliseconds)
    state.holdMode = false
    state.analyzing = false
}
```

És most ez van:

```kotlin
scope.launch {
    // finally, not two plain lines: if the analysis throws, the flags
    // still have to come back or the button stays locked for good
    try {
        onAnalyze()
    } finally {
        state.holdMode = false
        state.analyzing = false
    }
}
```

A `finally`-t azért tettem bele, amire te is figyelmeztettél a README-ben: ha a
két jelző nem áll vissza, a gomb örökre zárolva marad — egy hálózati hiba pedig
bármikor előfordulhat. **A `state.analyzing` és a `state.holdMode` logikádhoz
egyébként nem nyúltam**, ugyanazok a jelzők, ugyanakkor állnak vissza.

### c) Az `UploadScreen` kapott egy `runAnalysis()` függvényt

Ez dönti el, mit küldjön, és ez mutatja meg az eredményt:

```kotlin
suspend fun runAnalysis() {
    val startedOn = viewModel.photo?.uri to viewModel.link

    val result = if (viewModel.link.isNotBlank()) {
        analyzeLink(viewModel.link)
    } else {
        viewModel.loadOriginalBitmap(ANALYSIS_MAX_SIDE)
            ?.let { analyzeImage(it) }
            ?: AnalysisResult.Failure("The image could not be read.")
    }

    if (viewModel.photo?.uri to viewModel.link != startedOn) return

    showMessage(/* ... */)
}
```

Két dolog benne szándékos:

- **A `startedOn` összehasonlítás** arra a helyzetre van, amire a README
  figyelmeztet: egy másik appból megosztott link **elemzés közben is
  lecserélheti a tartalmat**, mert az activity-n érkezik, nem a zárolt
  felületen. Ha a tartalom közben megváltozott, egyszerűen nem mutatok eredményt
  — nem lenne jó olyan képről beszámolni, ami már nincs ott.
- **`loadOriginalBitmap()`**, nem `loadFramedBitmap()`: a javasolt bekötésedben
  is ez volt, és a fejezet címe is „A fotó (keretezés nélkül) elérése
  elemzéshez". Szóval a teljes képet küldöm, nem a keretre vágottat. Ha ez mégsem
  így volt szánva, szólj.

Az eredmény a meglévő `showMessage()` snackbaredben jelenik meg, mert
eredménynézet még nincs (`frontend.val.md` B1).

---

## Amit nem tudtam tesztelni

**Nincs fizikai Android készülékem**, csak emulátorban tudtam próbálni. A
README-ben azt írtad, hogy valódi eszközön futtassam, mert a kamerát és a
megosztást úgy sokkal egyszerűbb tesztelni — ezt sajnos nem tudom megtenni, szóval
ezek rád maradnak:

| Amit nem tudtam próbálni | Miért nem | Mit érdemes megnézned |
|---|---|---|
| **Kamerával készített fotó** | Az emulátor virtuális kamerája szintetikus tesztképet ad, nincs rajta ruha | Fotózz le egy ruhát, és tartsd nyomva a gombot |
| **Megosztás TikTokból / Instagramból** | Ezek az appok nincsenek az emulátoron | Ossz meg egy videót az appnak, és indítsd el az elemzést — 501-et kell kapnod, az a helyes, a link mód még nincs kész |
| **Galériából választott HEIC fotó** | Az emulátor galériájában nincs igazi telefonos HEIC kép | **Ez a legfontosabb**: válassz egy frissen fotózott képet a galériából, mert pont a HEIC miatt tömörítek JPEG-be |
| **Fizikai telefonon a hálózat** | A `10.0.2.2` cím csak emulátorból jelenti a gépet | Lásd `frontend.val.md` B2 |

Amit **le tudtam tesztelni**:

- a backend oldalát teljesen: minden válaszkód, ruhás és ruha nélküli kép
- hogy a Kotlin kód és a teljes debug APK hibátlanul lefordul
- a `requirements.txt`-et egy üres környezetben, hogy nálad is feltelepüljön

## Hogyan tudod kipróbálni

1. A cleartext sor **már benne van** a manifestben (tesztelés miatt tettem bele,
   `frontend.val.md` A1) — ehhez nem kell tenned semmit, csak döntened róla.
2. **Indítsd el a backendet a saját gépeden.** A telepítés és az indítás lépései
   a [`futtatas.md`](futtatas.md)-ben vannak, az API kulcsot pedig külön odaadom.
   (Ha nem akarsz ezzel foglalkozni, szólj, és elindítom az enyémen.)
3. Emulátorban indítsd az appot (a `10.0.2.2` cím csak emulátorból jó).
4. Válassz egy képet, amin ruha van, és tartsd nyomva a gombot.

Ha minden rendben, a snackbarban megjelennek a ruhadarabok nevei, például
`Jeans, Top, Pants`.

Az app induláskor megkérdezi, hogy engedélyezed-e a helyi hálózat elérését: ezt
engedélyezd, különben Android 17-en nem éri el a backendet (`frontend.val.md` A2).

Ha azt látod, hogy „Could not reach the server", akkor nem fut a backend (vagy
kivettük közben a cleartext sort, illetve a helyi hálózati engedélyt). A szerver ablakában minden beérkező kérés
megjelenik egy sorban, abból látszik, eljutott-e odáig egyáltalán — a hibakeresés
a `futtatas.md` végén van táblázatban.

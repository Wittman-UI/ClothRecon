# Amit kérek tőled

A `README.md` alapján dolgoztam, amit nekem írtál. Amit ott átadtál a backend
oldalnak, azt megírtam — hogy pontosan mit, az a
[`frontend.kesz.md`](frontend.kesz.md) fájlban van. Amihez nem adtál
felhatalmazást, ahhoz nem nyúltam: az van ebben a fájlban.

A fájl két részre van osztva:

- **A. rész — ez kell** az elemzés működéséhez. Két pont van benne, és mindkettőt
  tesztelés miatt már hozzáadtam, szóval döntened kell róluk
- **B. rész — ez ajánlott**, a UI-ra vonatkozik, és nélküle is működik minden

---

# A. rész — ami kell, különben nem működik

## A1. `AndroidManifest.xml` — cleartext HTTP (ezt hozzáadtam, döntsd el, maradhat-e)

**Ezt az egy sort tesztelés miatt magam írtam hozzá.** Nélküle egyetlen hívás sem
fut le, szóval nem tudtam volna kipróbálni, hogy egyáltalán működik-e az elemzés.
Külön szólok róla, mert a README-ben ezt nem adtad át nekem: a te fájlod, és a te
döntésed, hogy így marad-e.

Ez került az `<application>` tagre:

```xml
android:usesCleartextTraffic="true"
```

**Miért kell:** az `INTERNET` engedély önmagában nem elég. A backend sima HTTP-n
fut (a gépemen, nincs TLS), amit az Android 9 (API 28) óta alapból blokkol.
Enélkül minden elemzés ezzel a snackbar üzenettel végződik: „Could not reach the
server. Is the backend running?" — pedig a backend fut, csak a platform már a
kapcsolat előtt eldobja a hívást (`CLEARTEXT communication not permitted`).

**Amit érdemes tudni róla:** ez az attribútum az egész appra engedi a
titkosítatlan HTTP-t, minden buildben. A szebb megoldás egy
`res/xml/network_security_config.xml` lenne, ami csak a `10.0.2.2`-re engedi, és
csak debug buildben — **de a `res/` mappát kizártad a README-ben, oda nem
nyúltam.** Ha átteszed oda, szólj, és kiveszem ezt a sort.

A manifestbe egy kommentet is írtam a sor fölé, hogy később is látszódjon, miért
van ott.

## A2. Helyi hálózati engedély — Android 17 (ezt is hozzáadtam, döntsd el, maradhat-e)

**Ezt is tesztelés miatt írtam hozzá, és a README-ben ezt sem adtad át.** Nélküle
Android 17-en egyetlen elemzés sem jut el a backendig.

**Miért kell:** az app `targetSdk = 37`-re készül, vagyis Android 17-re. Az
Android 17-től kezdve egy app **csak külön engedéllyel érhet el helyi hálózati
címet**, és a `10.0.2.2` (az emulátorból a gépem) ilyennek számít. Az engedély
nélkül a rendszer csendben eldobja a kérést, és az app csak annyit lát, hogy
„Could not reach the server" — pedig a backend fut, és a cleartext sor (A1) is
benne van. Ezt úgy derítettem ki, hogy az emulátor parancssorából ugyanaz a kérés
átment, az appból viszont nem.

Két helyen változtattam:

**`AndroidManifest.xml`** — egy sor, kommenttel:

```xml
<uses-permission android:name="android.permission.ACCESS_LOCAL_NETWORK" />
```

**`MainActivity.kt`** — ez futás közben kért engedély (mint a kamera), ezért
kódot is kellett írni hozzá, ugyanúgy, ahogy a `cameraPermission`-t megcsináltad:

- a fájl elején egy `LOCAL_NETWORK_PERMISSION` konstans és egy
  `hasLocalNetworkPermission()` függvény. A konstans szövegként van megadva, nem
  `Manifest.permission.…`-ként, hogy régebbi SDK-val is forduljon. A függvény
  Android 17 alatt mindig `true`-t ad, ott nincs ilyen engedély;
- az `UploadScreen`-ben egy `localNetworkPermission` launcher és egy
  `LaunchedEffect(Unit)`, ami **az app indulásakor egyszer megkérdezi** az
  engedélyt, hogy ne az első elemzés közben ugorjon fel;
- a `runAnalysis()` elején egy ellenőrzés: ha az engedély közben sincs meg, újra
  kéri, és a snackbarban kiírja: „Allow local network access, then try again."
  Így a felhasználó nem a félrevezető „Could not reach the server" üzenetet
  kapja.

**Amit érdemes tudni róla:** ha a backend egyszer rendes, interneten elérhető
címre kerül (nem helyi IP-re), ez az engedély már nem kell, és kivehető. Addig
viszont fejlesztéshez szükséges. Ha a felugró ablakot máshol vagy máshogy
szeretnéd (például csak az első elemzéskor), az UI döntés — szólj, és átteszem.

---

# B. rész — ami ajánlott, de nélküle is megy

Ezek mind működő állapotból indulnak. Egyik sem blokkol semmit, csak szebb vagy
kényelmesebb lesz tőlük.

## B1. Az eredmény megjelenítése — a te döntésed

A README-ben ezt írtad: *„Eredménynézet még nincs. Az eredmény helye még nyitott
kérdés."* Mivel nem adtad át, és ez tisztán UI munka, nem csináltam hozzá új
felületet.

**Addig a meglévő `showMessage()` snackbaredben jelenik meg az eredmény**, három
esetben:

| Eset | Mit mutat most |
|---|---|
| Van ruha a képen | a nevek felsorolva, például `Jeans, Top, Pants` |
| Nincs ruha a képen | `No clothing found in this image.` (ez **nem hiba**, 200-as válasz!) |
| Hiba | a szerver rövid magyarázata, vagy hálózati hibánál egy mondat |

Ha rendes eredménynézetet csinálsz, az adat formátuma a
[`frontend.md`](frontend.md) 2. pontjában van. Szólj, ha szeretnéd, hogy az
`Analysis.kt` egy állapotot adjon ki a snackbar helyett (`AnalysisResult` már
most is ilyen), ahhoz igazítom.

## B2. `app/build.gradle.kts` — a base URL beégetve van

A backend címe most egy konstans az `Analysis.kt` elején:

```kotlin
private const val BACKEND_URL = "http://10.0.2.2:8000"
```

**Emulátorban ez működik.** Fizikai telefonon viszont a gépem helyi IP-je kell,
szóval váltáskor kódot kell szerkeszteni. (Szerintem egyéni készüléken ez
változik, majd megnézem.)

Ha szebben szeretnéd, `buildConfigField` a megoldás. Ehhez **AGP 8 óta külön be
kell kapcsolni** a `buildConfig`-ot, ami most nincs bekapcsolva — és ez a te
fájlod, ezért nem nyúltam hozzá:

```kotlin
buildFeatures {
    compose = true
    buildConfig = true   // ez ma hiányzik
}

defaultConfig {
    // ...
    buildConfigField("String", "BACKEND_URL", "\"http://10.0.2.2:8000\"")
}
```

## B3. HTTP library — ha szeretnél egyet

Nincs HTTP kliens a függőségek között, és nem is adtam hozzá: a
`build.gradle.kts` a te fájlod, és a README-ben azt írtad, hogy a könyvtárak
abban vannak.

Ezért az `Analysis.kt` a platformban már meglévő `HttpURLConnection`-re és
`org.json`-ra épül. **Működik, és nulla új függőség** — de kézzel állítja össze a
multipart kérést, ami nem a legszebb kód.

Ha szeretnél rendes klienst, a te döntésed, melyik:

- **OkHttp** — a legkevesebb új fogalom, a `MultipartBody.Builder` készen van benne
- **Ktor client** — ha coroutine-os, Kotlin-natív API-t szeretnél
- **Retrofit** (OkHttp felett) — ha arra számítasz (ezt egyelőre én nem tudom), hogy sok végpont lesz

Írd meg, melyiket választod, és átírom rá az `Analysis.kt`-t. **Nem sürgős**, a
mostani megoldás működik.

## B4. A hold animáció hossza

A régi 6 másodperces időzítő helyén most a valódi hívás van, szóval az
„elemzés” állapot **pontosan addig tart, amíg a backend válaszol**. Nálam a
Vision általában 1–2 másodperc alatt válaszol, ami jóval rövidebb a 6
másodpercnél, ezért az elemzés alatti állapot most rövidebb ideig látszik.

Ha szeretnéd, hogy legyen egy minimális ideje, hogy ne villanjon, az UI döntés —
nem nyúltam hozzá.

---

## Amiben döntést kérek

Ezekre elég egy-egy mondat:

1. **A cleartext sor** (A1), amit tesztelés miatt hozzáadtam: maradhat így, vagy
   átteszed a `network_security_config.xml`-be? Ha átteszed, kiveszem.
2. **A helyi hálózati engedély** (A2), amit szintén tesztelés miatt adtam hozzá:
   maradhat így, és jó helyen kérdez rá az app (induláskor)?
3. **Az eredménynézet** (B1): maradhat a snackbar egyelőre, vagy csinálsz hozzá
   felületet? Ha igen, kell neked állapot a snackbar helyett?
4. **A `score`-t** (a 0–1 közötti biztonsági szám) mutassuk a felhasználónak,
   vagy csak belső infó legyen? Most nem mutatom.
5. **Link mód**: a backend egyelőre 501-et ad rá, és az app most ki is írja a
   szerver magyarázatát. Jó így, vagy a linknél inkább ne is induljon el az
   elemzés, amíg nincs kész?

---

## Két dolog, amit érdemes tudnod

### A duplikált neveket a frontend szűri

Ugyanaz a név **többször is jöhet** a backendtől (például a „Top" kétszer), mert
a Vision ugyanazt a ruhadarabot két helyen is megtalálja a képen. Egyetértek
veled abban, hogy ezt itt jobb szűrni, eggyel kevesebb hátsó munka — **a
snackbarban már `distinctBy { it.name }`-mel megy**. Ha rendes eredménynézetet
csinálsz, ott is érdemes.

### HEIC — pontosítás a README-hez

A README-ben a cache-ben lévő fájlról ez áll: *„Közvetlenül feltöltheted,
dekódolás nélkül."* A Google Visionnél ez sajnos nem működik: a galériából
választott fájl — ahogy te is írod — bájtról bájtra másolata az eredetinek, ami
mai telefonon gyakran **HEIC**, és **a Vision a HEIC-et nem tudja feldolgozni**.

Ezt nem tudhattad, ez a Vision megkötése, nem a te kódod hibája. Ezért a
`loadOriginalBitmap()`-ot használom (ahogy a README javasolt bekötésében is van),
és JPEG-be tömörítem feltöltés előtt. **Neked ezzel nem kell semmit tenned.**

---

## Amire számíthatsz a jövőben

A válasz JSON **bővülni fog** (részletes ruhatípus, „hol kapható" linkek).
A mostani `has_clothing` és `items` kulcsokat **megtartom**, az új dolgok új
kulcsokként jönnek — szóval amit most megírsz, nem fog eltörni.

Ha a frontendnek valamilyen konkrét struktúra kényelmesebb lenne, **most szólj**,
mert most még szabadon alakítható.

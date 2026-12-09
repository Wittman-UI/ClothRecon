# Kért változtatások a frontendben

Ebben a fájlban azok a frontend-változtatások vannak összegyűjtve, amiket a
backend bekötése megkíván, de az elemzéshez nem szügséges .


Az elemzés bekötését (a hálózati hívást és a válasz feldolgozását) én írom meg,
az le van írva a [`frontend.md`](frontend.md) fájlban.

Minden pontnál ott van a **fájl**, hogy **miért** kell, és hogy **mi történik, ha
kimarad**.

---

## 1. `app/src/main/AndroidManifest.xml` — internet engedély és cleartext HTTP

**Miért:** jelenleg csak a `CAMERA` engedély van kérve, internet nincs. Az app
így egyáltalán nem tud hálózatot használni.

Kell egy új sor a `<manifest>` tagen belülre:

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

**Plusz:** a backend sima HTTP-n fut (fejlesztői gép, nincs TLS), amit az
Android 9 (API 28) óta alapból blokkol. Ezért vagy az `<application>` tagre:

```xml
android:usesCleartextTraffic="true"
```

vagy — ha szebben szeretnéd — egy `res/xml/network_security_config.xml`, ami
csak a `10.0.2.2`-re és a helyi hálózatra engedi a cleartextet, és csak a debug
buildben. **ezt rád bízom**, a backendnek mindegy.

**Ha kimarad:** minden hálózati hívás azonnal hibára fut
(`SecurityException`, illetve `CLEARTEXT communication not permitted`).

---

## 2. `app/build.gradle.kts` — HTTP library

**Miért:** nincs HTTP kliens a függőségek között (se OkHttp, se Retrofit, se
Ktor), és JSON-feldolgozó sincs.

Valamelyik kell, és **a te döntésed, melyik**.

- **OkHttp** — a legkevesebb új fogalom, a `MultipartBody.Builder` készen van benne
- **Ktor client** — ha coroutine-os, Kotlin-natív API-t szeretnél
- **Retrofit** (OkHttp felett) — ha arra számítasz(ezt egyelőre én nem tudom), hogy sok végpont lesz

A JSON-hoz vagy `kotlinx-serialization` (ehhez a Kotlin serialization plugin is
kell a `gradle/libs.versions.toml`-ba), vagy a beépített `org.json` .

**Amit kérek:** írd meg, melyiket választottad, és ahhoz igazítom az
elemzés kódját. Addig nem tudjuk véglegesíteni a hívást.

---

## 3. `app/build.gradle.kts` — a base URL ne legyen beégetve

**Miért:** emulátorban `10.0.2.2:8000`, fizikai telefonon a PC helyi IP-je,
később meg egy igazi szerver. Ha a kódban van, minden váltáshoz kódot kell
szerkeszteni.(szerintem egyéni készüléken, ez változik,majd megnézem)

Javaslat: `buildConfigField`. Ehhez **AGP 8 óta külön be kell kapcsolni** a
`buildConfig`-ot, ami most nincs bekapcsolva:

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

**Ha kimarad:** működni fog, csak a címet a kódba kell írni, és minden
emulátor ↔ telefon váltásnál át kell írni.

---

## 4. `app/src/main/java/com/wit/clothrecon/MainActivity.kt:598` — szólunk előre

**Ez nem kérés, hanem figyelmeztetés, hogy ne írjunk egymás kódjára.**

Itt van most a szimulált elemzés, és **ezt az egy helyet módosítom**
(ez tartozik az elemzéshez):

```kotlin
scope.launch {
    delay(6000.milliseconds) // TODO: replace with the real analysis. Unlock when it finishes.
    state.holdMode = false
    state.analyzing = false
}
```

A `delay(6000)` helyére kerül a valódi hívás, a `state.analyzing` /
`state.holdMode` logikát pedig érintetlenül hagyjuk — csak `finally`-be tesszük
a visszaállítást, hogy egy hálózati hiba ne hagyja örökre zárolva a gombot.



---

## 5. Az eredmény megjelenítése — UI, a te döntésed

**Miért:** az elemzés eredményének megjelenítésére ma semmi nincs az UI-ban.
A backend már ad adatot, de nincs hova tenni. Ez tisztán UI munka, ezért nem
nyúlok hozzá.

Három esetet kell kezelni:

- **`has_clothing == true`** — a találatok listája (név + esetleg pontszám).
  **Figyelem:** ugyanaz a név **többször is szerepelhet** (a példában a „Top"
  kétszer), mert a Vision ugyanazt a ruhadarabot két helyen is megtalálja a
  képen. Vagy szűrd nevenként a legjobb pontszámúra, vagy szólj, és **a
  backendben szűrjük** — szerintem az utóbbi jobb, akkor neked nem kell vele
  foglalkozni.
- **`has_clothing == false`** — „Nem találtunk ruhát ezen a képen" típusú
  üzenet. **Ez nem hiba, 200-as válasz!**
- **hiba** — a válasz `detail` szövegének kiírása. Erre jó lesz a már létező
  `showMessage()` snackbar függvény az `UploadScreen`-ben.

Az adat formátuma a [`frontend.md`](frontend.md) 2. pontjában van.

---

## 6. Amiben döntés kell.

Ezekre elég egy-egy mondat válasz, de a kód véglegesítéséhez kellenek:

1. **Melyik HTTP library?** (2. pont) — enélkül nem tudjuk megírni a hívást.
2. **Framed vagy original kép** menjen fel? A `loadFramedBitmap()` azt küldi,
   amit a felhasználó a kereten belül *lát* (9:16, 1:1 vagy 16:9 kivágás), a
   `loadOriginalBitmap()` a teljes képet. Szerintem a framed a helyes — amit a
   user bekeretezett, azt akarja elemezni —, de ez UI kérdés, a te hívásod.
3. **A duplikált neveket** a backend szűrje, vagy a frontend?(szerintem frontend jobb lenne,eggyel kevesebb hátsó munka) (5. pont)
4. **A `score`-t** mutassuk a felhasználónak, vagy csak belső infó legyen?
5. **A 6 másodperces hold animáció**: a valódi hívás ennél rövidebb is lehet.
   Legyen minimum megjelenítési idő, hogy ne villanjon? Ez UI döntés.
6. **Link mód**: mit mutasson az app addig, amíg 501 jön? A felhasználó ma be
   tud írni egy TikTok linket, és a backend azt mondja, nincs kész.

---

## 7. jövő(ami lehet)

A válasz JSON **bővülni fog** (részletes ruhatípus, „hol kapható" linkek).
A mostani `has_clothing` és `items` kulcsokat **megtartjuk**, az új dolgok új
kulcsokként jönnek — szóval amit most megírsz, nem fog eltörni.



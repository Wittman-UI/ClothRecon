# Az elemzés bekötése a frontendbe

Ez a dokumentum arról szól, **hogyan kell a frontendnek meghívnia a backendet**,


Minden más szükséges változtatást — AndroidManifest engedélyek, Gradle
függőségek, az eredmény megjelenítése az UI-ban , le van
írva a [`frontend.val.md`](frontend.val.md) fájlban




---

## 1. Mi működik ma a backend oldalon

A `POST /analyze` **képpel már működik és tesztelt**: a Google Cloud Vision
OBJECT_LOCALIZATION alapján megmondja, van-e ruha a képen, és milyen.

Példa egy valódi válaszra (egy ember kabátban):

```json
{
  "has_clothing": true,
  "items": [
    { "name": "Jeans", "score": 0.83 },
    { "name": "Top",   "score": 0.69 },
    { "name": "Top",   "score": 0.58 },
    { "name": "Pants", "score": 0.55 }
  ]
}
```

Ruha nélküli képre (például egy macska):

```json
{ "has_clothing": false, "items": [] }
```

A **link mód még nem kész** — ha `link`-et küldesz, HTTP 501-et kapok.

---

## 2. Az API szerződés

### Cím

| Hol fut az app | Base URL |
|---|---|
| Android emulátor | `http://10.0.2.2:8000` |
| Fizikai telefon (ugyanazon a Wi-Fi-n) | `http://<a PC helyi IP-je>:8000` |

A szerver `http`, nem `https` (fejlesztői gép, nincs TLS).

### A kérés

```
POST /analyze
Content-Type: multipart/form-data
```

| Mező | Típus | Megjegyzés |
|---|---|---|
| `image` | fájl | **JPEG.** A mező neve pontosan `image` legyen. |
| `link` | szöveg | Opcionális, a link módhoz. egyelőre 501-et ad vissza. |

Egy kérésben vagy `image`, vagy `link` menjen, ne mindkettő. A szerver
`multipart/form-data`-t vár, **nem JSON body-t**.

### A válaszok

| HTTP | Mit jelent | Body |
|---|---|---|
| 200 | Sikeres elemzés | `{"has_clothing": bool, "items": [{"name": str, "score": float}]}` |
| 400 | Se kép, se link nem jött | `{"detail": "Küldj képet vagy linket."}` |
| 501 | Link módot kértél, az még nincs kész | `{"detail": "A link mód még nincs kész."}` |
| 500 | A szerver nincs jól beállítva (hiányzó API kulcs) | `{"detail": "Hiányzik a GOOGLE_API_KEY."}` |
| 502 | A Google Vision hívás hibázott | `{"detail": "Google Vision hiba"}` |

A `detail` mező minden hibánál ott van, és rövid, a felhasználónak is
megjeleníthető szöveg. A `score` 0 és 1 közötti szám; a backend a 0.5 alatti
találatokat már el is dobja.

---

## 3.  az elemzés

### a) Új fájl a hálózati hívásnak

Hogy a meglévő kódba minél kevesebbet kelljen belenyúlni, az elemzés külön
fájlba kerül, például `app/src/main/java/com/wit/clothrecon/Analysis.kt`.
Ebben lesz:

- a `POST /analyze` hívás (multipart, `image` mező)
- a válasz JSON kiolvasása egy Kotlin adatosztályba
- a hibák átfordítása felhasználónak mutatható szöveggé

```kotlin
data class ClothingItem(val name: String, val score: Float)

sealed interface AnalysisState {
    object Idle : AnalysisState
    object Loading : AnalysisState
    data class Success(val hasClothing: Boolean, val items: List<ClothingItem>) : AnalysisState
    data class Error(val message: String) : AnalysisState
}
```

Ehhez kell egy HTTP library és egy base URL beállítás — ezeket a
`frontend.val.md` 1. és 2. pontja .

### b) A kép előkészítése: JPEG-be kell tömöríteni

Ez a legfontosabb technikai tudnivaló. A `PhotoViewModel.copyToCache()` a
kiválasztott fájlt **változtatás nélkül** másolja a cache-be. Egy mai Android
telefon galériájából ez gyakran **HEIC** fájl, és **a Google Vision a HEIC-et
nem tudja feldolgozni**. Ha nyersen töltjük fel, 502-t fogunk kapni, látszólag
ok nélkül.

(A videóból kivágott képkocka, `setFrame()`, már JPEG — az rendben van.)

Szóval feltöltés előtt Bitmapből JPEG-et kell készíteni. Erre a
`PhotoViewModel`-ben **már ott van két kész belépési pont**, amit nem kell
módosítani, csak meghívni:

```kotlin
suspend fun loadOriginalBitmap(maxSide: Int = 2048): Bitmap?
suspend fun loadFramedBitmap(maxSide: Int = 2048): Bitmap?
```

Mindkettő helyesen elforgatja a képet az EXIF alapján, és lekicsinyíti. Ezek
egyikéből egy `compress(Bitmap.CompressFormat.JPEG, 90, out)` adja a feltöltendő
bájtokat. Egy 1024–1600 px-es leghosszabb oldal a Visionnek bőven elég, és
sokkal gyorsabb a feltöltés.

**Egyeztetni kell** (lásd `frontend.val.md` 5. pont): a `loadFramedBitmap()` azt
küldi, amit a felhasználó a kereten belül *lát* (9:16, 1:1 vagy 16:9 kivágás), a
`loadOriginalBitmap()` a teljes képet.

### c) A `MainActivity.kt:598` TODO kiváltása

Itt van most a szimulált elemzés:

```kotlin
state.analyzing = true
haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
scope.launch {
    delay(6000.milliseconds) // TODO: replace with the real analysis. Unlock when it finishes.
    state.holdMode = false
    state.analyzing = false
}
```

A `delay(6000)` helyére jön a valódi hívás. A meglévő `state.analyzing`
mechanizmus pont jó erre: amíg igaz, a gomb zárolt. Két dologra kell figyelni:

- A hívás **hibázhat is**, nem csak sikerülhet. A `holdMode`/`analyzing`
  visszaállítása `finally`-be kerüljön, különben egy hálózati hiba után a gomb
  örökre zárolva marad.
- A valódi hívás lehet, hogy **1 másodperc alatt** lefut, a mostani animáció
  viszont 6 másodperc. Érdemes lehet egy minimum megjelenítési idő, hogy ne
  villanjon .

Ez az egyetlen pont, ahol a `MainActivity.kt`-be bele kell nyúlni, és pontosan
az elemzés indítása. 

### d) Timeout

A backend 20 másodpercet vár a Google Visionre. A kliens timeoutja ennél
nagyobb legyen (30 másodperc körül), különben a kliens hamarabb feladja, mint a
szerver. Ez a hálózati kliens beállítása, tehát a mi részünk.

---

## 4. tesztek

A backendet a fejlesztői gépen kell futtatni:

```powershell
cd backend
.venv\Scripts\activate
uvicorn main:app --reload --host 0.0.0.0
```

Ha fut, **böngészőből is próbálható**, app nélkül: `http://localhost:8000/docs`
— ott a `/analyze` végpontnál van egy „Try it out" gomb, feltöltesz egy képet, és
látod a pontos választ. Érdemes ezzel kezdeni.

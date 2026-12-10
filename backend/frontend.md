# Az elemzés bekötése a frontendbe

Ez a dokumentum a **szerződés**: mit küld az app a backendnek, és mit kap vissza.

A másik két fájl:

- [`frontend.kesz.md`](frontend.kesz.md) — **mit írtam meg** a frontendben, fájlonként
- [`frontend.val.md`](frontend.val.md) — **mit kérek tőled**, két részre osztva
  (ami kell, és ami csak ajánlott)

A `README.md` alapján dolgoztam, amit nekem írtál. Amit ott átadtál a backend
oldalnak, azt megírtam; amihez nem adtál felhatalmazást, ahhoz nem nyúltam.

---

## 1. Mi működik ma a backend oldalon

A `POST /analyze` **képpel működik és tesztelt**: a Google Cloud Vision
OBJECT_LOCALIZATION alapján megmondja, van-e ruha a képen, és milyen.

Példa egy valódi válaszra (egy ember farmerben és felsőben):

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

A **link mód még nem kész** — `link` küldésére HTTP 501 a válasz, és az app ki is
írja a magyarázatot.

---

## 2. Az API szerződés

### Cím

| Hol fut az app | Base URL |
|---|---|
| Android emulátor | `http://10.0.2.2:8000` |
| Fizikai telefon (ugyanazon a Wi-Fi-n) | `http://<a gépem helyi IP-je>:8000` |

A szerver `http`, nem `https` (a gépemen fut, nincs TLS). Emiatt kellett a
manifestbe a cleartext sor, amit tesztelés miatt hozzáadtam — lásd
`frontend.val.md` A1. Android 17-en ezen felül a helyi hálózati engedély is kell,
mert a `10.0.2.2` helyi címnek számít — lásd `frontend.val.md` A2.

### A kérés

```
POST /analyze
Content-Type: multipart/form-data
```

| Mező | Típus | Megjegyzés |
|---|---|---|
| `image` | fájl | **JPEG.** A mező neve pontosan `image`. |
| `link` | szöveg | A link módhoz. Egyelőre 501-et ad vissza. |

Egy kérésben vagy `image`, vagy `link` megy, soha nem mindkettő. A szerver
`multipart/form-data`-t vár, **nem JSON body-t**.

### A válaszok

| HTTP | Mit jelent | Body |
|---|---|---|
| 200 | Sikeres elemzés | `{"has_clothing": bool, "items": [{"name": str, "score": float}]}` |
| 400 | Se kép, se link nem jött | `{"detail": "Send an image or a link."}` |
| 501 | Link módot kért, az még nincs kész | `{"detail": "Link mode is not ready yet."}` |
| 500 | A szerver nincs jól beállítva (hiányzó API kulcs) | `{"detail": "The server is missing its API key."}` |
| 502 | A Google Vision hívás hibázott | `{"detail": "Google Vision error"}` |
| 502 | A Google Vision nem válaszolt időben, vagy nem érhető el | `{"detail": "Google Vision did not answer."}` |
| 502 | A Google Vision nem tudta feldolgozni a képet | `{"detail": "Google Vision could not read the image."}` |

Minden hibánál van `detail` mező, és az rövid, **angol**, felhasználónak is
megjeleníthető szöveg — az `Analysis.kt` pontosan ezt adja tovább a snackbarnak.
Azért angol, mert az app felülete is angol. A `score` 0 és 1 közötti szám; a 0.5
alattiakat a backend már el is dobja.

---

## 3. Hogyan küldöm az elemzést

A részletes leírás a [`frontend.kesz.md`](frontend.kesz.md)-ben van, itt csak az,
ami a szerződéshez tartozik:

- **JPEG-et küldök**, nem a cache-ben lévő fájlt. A galériából választott fájl
  mai telefonon gyakran HEIC, amit a Vision nem tud feldolgozni. Ezért
  `loadOriginalBitmap()` + `compress(JPEG, 90)`.
- **A kép leghosszabb oldala 1600 px.** A Visionnek ennél több nem kell, és így
  gyors a feltöltés.
- **A teljes képet küldöm** (`original`), nem a keretre vágottat — a javasolt
  bekötésedben is ez volt.
- **A kliens 30 másodpercet vár.** A backend maga 20 másodpercet vár a Visionre,
  szóval a kliensnek ennél tovább kell.
- **Az elemzés megszakad, ha közben megváltozik a tartalom** (megosztott link
  érkezhet elemzés közben) — erre te figyelmeztettél a README-ben.

---

## 4. Hogyan tudod tesztelni

A backendet a **saját gépeden is tudod futtatni** — a telepítés és az indítás
lépései a [`futtatas.md`](futtatas.md)-ben vannak, az API kulcsot külön odaadom.

Indítás, ha a telepítés már megvan:

```powershell
cd backend
.venv\Scripts\activate
uvicorn main:app --reload --host 0.0.0.0
```

Ha fut, **böngészőből is próbálható**, app nélkül: `http://localhost:8000/docs`
— ott a `/analyze` végpontnál van egy „Try it out" gomb, feltöltesz egy képet stb.

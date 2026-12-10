# Hogyan futtasd a backendet

Ez a leírás neked szól, hogy ne kelljen rám várnod: a backendet a saját gépeden is
el tudod indítani, és onnantól az emulátorból működik az elemzés.

**Az API kulcsot külön odaadom neked** — azt soha ne tedd a repóba.


Egyszer kell végigmenni az 1–4. lépésen, utána már csak az 5. lépés (indítás)
kell minden alkalommal.

---

## 1. Python

Kell **Python 3.11 vagy újabb**. Ellenőrizd PowerShellben:

```powershell
python --version
```

Ha nincs, a [python.org](https://www.python.org/downloads/) oldaláról telepítsd.
A telepítőben pipáld be az **„Add python.exe to PATH"** opciót, különben a
`python` parancs nem fog működni.

## 2. Virtuális környezet

A `backend` mappában hozz létre egy saját virtuális környezetet. Ez egy elkülönített
Python a projektnek, hogy a csomagok ne a rendszer Pythonjába kerüljenek:

```powershell
cd backend
python -m venv .venv
```

Ez létrehoz egy `.venv` mappát. **Ez nincs a repóban** (a `.gitignore` kizárja),
ezért kell neked sajátot csinálnod — az enyém az én gépemen van.

## 3. Csomagok telepítése

Aktiváld a környezetet, majd telepíts:

```powershell
.venv\Scripts\activate
pip install -r requirements.txt
```

Az aktiválás után a PowerShell promptod elé kiírja, hogy `(.venv)` — innen tudod,
hogy a jó Pythont használod.

Ha az aktiválás hibát ad (`running scripts is disabled`), akkor a PowerShell
tiltja a szkripteket. Ezzel engedélyezheted a saját felhasználódra:

```powershell
Set-ExecutionPolicy -Scope CurrentUser RemoteSigned
```

## 4. Az API kulcs

A `backend` mappában van egy `.env.example` fájl. **Készíts róla egy `.env` nevű
másolatot**, és írd bele a kulcsot, amit küldtem:

```
GOOGLE_API_KEY=a-kulcs-amit-kuldtem
```

- A `.env` fájl nem kerül fel a GitHubra, a `.gitignore` kizárja. Ezért kell
  sajátot csinálnod.
- Ha véletlenül mégis felkerül, azonnal szólj: akkor a kulcsot le kell tiltani a
  Google oldalán, mert a törlés után is visszakereshető marad.

## 5. Indítás

```powershell
cd backend
.venv\Scripts\activate
uvicorn main:app --reload --host 0.0.0.0
```

Ha elindult, ilyesmit ír ki:

```
Uvicorn running on http://0.0.0.0:8000 (Press CTRL+C to quit)
```

Ez addig fut, amíg ott hagyod. **Leállítás: Ctrl+C.** A `--reload` miatt ha
közben változik a `main.py`, magától újraindul.

---

## Hogy tudd, hogy tényleg működik

### Böngészőből, app nélkül

Nyisd meg: **http://localhost:8000/docs**

Ez a FastAPI saját tesztoldala, magától jön, nem írtam hozzá semmit. Itt tudod
kipróbálni az elemzést az app nélkül:

1. Kattints a `POST /analyze` sorra, hogy kinyíljon
2. Jobb oldalon a **„Try it out"** gomb
3. Az `image` mezőnél válassz egy képet, amin ruha van
4. A `link` mezőt **hagyd üresen**
5. **„Execute"**

Lent a „Server response"-ban `Code: 200` és ilyen válasz kell:

```json
{
  "has_clothing": true,
  "items": [{ "name": "Jeans", "score": 0.83 }]
}
```

Ha olyan képet töltesz fel, amin nincs ruha, akkor `has_clothing: false` jön, és
az **nem hiba** — a 200-as kód azt jelenti, hogy sikeresen megállapította, hogy
nincs rajta ruha.

### Az appból

Az app a `http://10.0.2.2:8000` címet használja, ami **az emulátorból a saját
gépedet jelenti**. Szóval ha a backend fut a gépeden, és az emulátorban indítod
az appot, működnie kell.

Fizikai telefonon más a helyzet: ott a gép helyi IP-je kellene a `10.0.2.2`
helyett, lásd `frontend.val.md` B2.

---

## Ha nem működik

| Amit látsz | Mi a baj |
|---|---|
| `Could not reach the server` az appban | Nem fut a backend, vagy kivettük a manifestből a cleartext sort (`frontend.val.md` A1) |
| `Allow local network access, then try again.` | Android 17-en az app induláskor engedélyt kér a helyi hálózatra, és azt elutasítottad. Engedélyezd (`frontend.val.md` A2) |
| A változtatásaim nem jelennek meg az emulátorban | Az Android Studio „Apply Changes” gombja (villám) nem viszi át a manifest változásait. Használd a zöld ▶ **Run** gombot |
| `Google Vision did not answer.` | A backend nem érte el a Google-t: nincs net, vagy túl lassú volt a válasz |
| `The server is missing its API key.` | Nincs `.env`, vagy nincs benne a `GOOGLE_API_KEY` |
| `Google Vision error` | A kulcs rossz, lejárt, vagy elfogyott a havi ingyenes keret |
| `ModuleNotFoundError: No module named 'fastapi'` | Nincs aktiválva a `.venv` (nem látod a `(.venv)` jelet), vagy kimaradt a 3. lépés |
| `uvicorn: command not found` | Ugyanaz: nincs aktiválva a környezet |

A szerver ablakában minden kérés megjelenik egy sorban, például:

```
INFO:  127.0.0.1:52582 - "POST /analyze HTTP/1.1" 200 OK
```

Ebből látod, hogy megérkezett-e egyáltalán a kérés az appból. Ha ott semmi nem
jelenik meg, akkor a kérés nem is jutott el a backendig — az hálózati vagy
manifest kérdés, nem backend hiba.

---

## A Google Vision ingyenes keret

A Vision havonta **1000 kép ingyen**. Ez bőven elég fejlesztéshez, de jó tudni,
hogy minden kép egy egységet fogyaszt, és **ugyanabból a keretből megy, ha
ugyanazt a kulcsot használjuk**.

Ha sokat akarsz tesztelni, érdemes **saját kulcsot** csinálnod a Google Cloud
Consolban (Vision API engedélyezése + API kulcs létrehozása) — akkor külön 1000
egységed van, és a két keret nem fogy közösen. Szólj, ha kell hozzá segítség.

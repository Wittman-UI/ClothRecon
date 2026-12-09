# Ami a backendben következik

Ez a terv arra, amit a válaszod után csinálok. Röviden már említettem: a Vision
megmondja, mi van a képen, és utána jön a „számítás", ami megkeresi, hol lehet
megvenni.

Most az elemzés egy lépésből áll, a tervben háromból:

```
kép ──> 1. Vision ──> 2. AI jellemzés ──> 3. keresés a boltokban ──> találatok az appnak
        (kész)         (ezt tervezem)       (ezt tervezem)
```

---

## 1. Vision — ez már kész

A Google Vision megmondja, **milyen ruhadarabok vannak a képen**, például
`Top`, `Pants`, `Jeans`. Ez most is fut, az app ezt mutatja a snackbarban.

A Vision ezen felül azt is megadja, **hol van a darab a képen** (egy
téglalapot). Ezt most még nem használom.

A Vision ennél többet nem tud: azt mondja, hogy „Top", de azt nem, hogy fehér,
bő szabású, y2k stílusú póló. Ezért kell a második lépés.

## 2. AI jellemzés — ezt tervezem

Minden megtalált ruhadarabot **kivágok a képből** a Vision téglalapja alapján, és
egy képet is értő AI modellnek küldöm el. A modell a lehető legpontosabban
leírja a darabot:

| Tulajdonság | Példa |
|---|---|
| típus | póló, oversized |
| szín | fehér |
| minta | csíkos |
| anyag | pamut |
| szabás | bő, rövid ujjú |
| stílus | y2k, streetwear |
| keresőkifejezések | `y2k t-shirt`, `oversized white tee` |

**Azért a kivágott darabot küldöm, nem az egész képet**, mert így a modell nem
keveri össze a darabokat (például a nadrág színét a felsővel), és pontosabb lesz
a leírás.

A jellemzés **mindig ugyanabban a szerkezetben** jön vissza, nem szabad
szövegként. Így a harmadik lépés gépileg fel tudja dolgozni, és az app is meg
tudja jeleníteni.

Hogy melyik AI modellt használom, azt még nemtudom:/

## 3. Keresés a boltokban — ezt tervezem, de itt van a legtöbb nyitott kérdés

A jellemzés keresőkifejezéseivel a backend **kijelölt boltokban és oldalakon**
megkeresi a hasonló termékeket. Az első ötletem a **Bershka** és a **Vinted**,
de ez nincs kőbe vésve.
maga a bolt lehet tobb is,de a vinted elég átfogó ,persze lehet a vinted+bolt opciók
**A legnehezebb rész ez lesz**, és ezt előre leírom, hogy ne érjen meglepetés:

- **Sem a Bershkának, sem a Vintednek nincs nyilvános keresési felülete (API)**
  külső fejlesztőknek.
- Az oldalaik automatikus letöltését (scraping) a felhasználási feltételeik
  általában tiltják. Ráadásul bármikor eltörhet, ha átalakítják az oldalt, és
  letilthatják érte a szervert.

Ezért ezeket a lehetőségeket nézem meg, mielőtt döntök:

| Megoldás | Előny | Hátrány |
|---|---|---|
| **Bolti oldal közvetlen keresése** (scraping) | pontosan az a bolt, amit szeretnénk | tilthatják, törékeny |
| **Keresőn keresztül** (például Google Shopping egy fizetős keresési szolgáltatással) | sok bolt egyszerre, szabályos | pénzbe kerül, kevésbé célzott |
| **Partnerprogramok (affiliate) termékadatai** | szabályos, és akár jutalékot is hozhat | csak azok a boltok, amelyek benne vannak |
| **Csak keresési link** (például megnyitja a Vinted keresést a kifejezéssel) | egyszerű, nem tilos | nem mi mutatjuk a termékeket, csak odavezetünk |

**Az utolsó a leggyorsabb első lépés**: a kifejezésből egy keresési linket
csinálok (például a Vinted keresőjébe `y2k t-shirt`), és az app azt nyitja meg.
Ez már működő élményt ad, amíg a többit kitaláljuk. én az utóbbi kettőt támogatom, utóbbi mükődhet a legjobban nekünk és a partnerprogram majd később(jóval!)

---

## Mit jelent ez neked, az appban

A válasz JSON **bővül**, de a mostani mezők **megmaradnak**: a `has_clothing` és
az `items` ugyanúgy jön, a `name` és a `score` is. Az új adatok új mezőkként
jönnek, szóval amit most megírtál, nem törik el.

Egy darab várhatóan így fog kinézni (a pontos formát még egyeztetjük):

```json
{
  "name": "Top",
  "score": 0.69,
  "description": {
    "type": "oversized t-shirt",
    "color": "white",
    "style": ["y2k", "streetwear"]
  },
  "matches": [
    {
      "shop": "Vinted",
      "title": "Y2K oversized tee",
      "price": "4 500 Ft",
      "url": "https://...",
      "image": "https://..."
    }
  ]
}
```

**Két dolog, amire számíts:**

- **Az elemzés lassabb lesz.** A mostani 1–2 másodperc helyett a jellemzés és a
  keresés miatt több másodperc is lehet. Lehet, hogy jobb lesz két lépésben
  visszaadni: először azonnal a Vision eredményét, utána a találatokat.
- **Kelleni fog egy eredménynézet.** Linkeket, képeket és árakat a snackbar nem
  tud megmutatni — ez a `frontend.val.md` B1 pontja, és a te döntésed.

---

## Amiben a véleményedet kérem

1. **Melyik boltok és oldalak legyenek az elsők?** 
2. **Elég első lépésnek a keresési link**, vagy rögtön termékeket szeretnél
   látni az appban? szerintem nagy az élmény külőnbsége !
3. **Az eredménynézet:** egy listát képzelsz el darabonként, vagy valami mást?
   Ehhez igazítom a JSON-t.
4. **Mehet két lépésben a válasz** (először a Vision, aztán a találatok), vagy
   inkább várjon az app, és egyben kapja meg?(szerintem egyben lenne érdemes és az analyze csúszka jelzi hol tart)

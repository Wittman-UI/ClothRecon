import base64
import os
from typing import Optional

import httpx
from dotenv import load_dotenv
from fastapi import FastAPI, File, Form, HTTPException, UploadFile

load_dotenv()
API_KEY = os.getenv("GOOGLE_API_KEY")

# A Vision által visszaadott tárgynevek közül ezeket tekintjük ruhának.
# Kipróbálás közben bővíthető.
CLOTHING = {
    "clothing", "shirt", "top", "pants", "jeans", "shorts", "dress",
    "skirt", "jacket", "coat", "outerwear", "sweater", "suit", "swimwear",
    "footwear", "shoe", "boot", "hat", "scarf", "tie", "belt", "glove",
    "sock", "handbag", "backpack", "sunglasses",
}

app = FastAPI()


async def detect_clothing(image_bytes: bytes) -> list[dict]:
    body = {
        "requests": [
            {
                "image": {"content": base64.b64encode(image_bytes).decode()},
                "features": [{"type": "OBJECT_LOCALIZATION", "maxResults": 20}],
            }
        ]
    }
    try:
        async with httpx.AsyncClient(timeout=20) as client:
            r = await client.post(
                "https://vision.googleapis.com/v1/images:annotate",
                params={"key": API_KEY},
                json=body,
            )
    except httpx.HTTPError:
        # Időtúllépés vagy nincs kapcsolat: enélkül egy üres 500-as menne vissza
        raise HTTPException(status_code=502, detail="Google Vision did not answer.")
    if r.status_code != 200:
        raise HTTPException(status_code=502, detail="Google Vision error")

    response = r.json()["responses"][0]
    # A Vision 200-zal is jelezhet hibát képenként (pl. olvashatatlan kép).
    # Ezt nem szabad "nincs rajta ruha"-ként visszaadni.
    if "error" in response:
        raise HTTPException(status_code=502, detail="Google Vision could not read the image.")

    objects = response.get("localizedObjectAnnotations", [])
    return [
        {"name": o["name"], "score": round(o["score"], 2)}
        for o in objects
        if o["name"].lower() in CLOTHING and o["score"] >= 0.5
    ]


@app.get("/")
def root():
    return {"status": "ok"}


@app.post("/analyze")
async def analyze(
    image: Optional[UploadFile] = File(None),
    link: Optional[str] = Form(None),
):
    if image is None and not link:
        raise HTTPException(status_code=400, detail="Send an image or a link.")
    if image is None:
        raise HTTPException(status_code=501, detail="Link mode is not ready yet.")
    if not API_KEY:
        raise HTTPException(status_code=500, detail="The server is missing its API key.")

    found = await detect_clothing(await image.read())
    if not found:
        return {"has_clothing": False, "items": []}

    # IDEIGLENES: itt jön majd az elemzés (ruhatípus, hol kapható)
    return {"has_clothing": True, "items": found}
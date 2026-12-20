import os
from typing import Literal
from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from google import genai
from google.genai import types
from pydantic import BaseModel, Field

app = FastAPI(title="Elite-Bot AI Trading Analyst API", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

SUPPORTED_PAIRS = {
    "XAUUSD",
    "BTCUSD",
    "EURUSD",
    "GBPUSD",
    "USDJPY",
    "AUDUSD",
    "USDCAD",
    "USDCHF",
    "NZDUSD",
}
ALLOWED_MIME = {"image/png", "image/jpeg", "image/jpg", "image/webp"}
MAX_IMAGE_BYTES = 10 * 1024 * 1024


class ChartAnalysisResponse(BaseModel):
    pair: str
    mode: str
    signal: Literal["BUY", "SELL", "NO_TRADE"]
    entry: str
    sl: str
    tp1: str
    tp2: str
    tp3: str
    confidence: int = Field(ge=0, le=100)
    alasan_teknikal: str
    syarat_konfirmasi: str
    disclaimer: str = (
        "Hanya untuk analisis dan pengujian. Tidak melakukan transaksi otomatis "
        "dan bukan jaminan profit."
    )


@app.get("/health")
def health_check():
    return {
        "status": "ok",
        "gemini_key_configured": bool(os.getenv("GEMINI_API_KEY")),
        "supported_pairs": sorted(SUPPORTED_PAIRS),
    }


@app.post("/analyze-chart", response_model=ChartAnalysisResponse)
async def analyze_chart(
    image: UploadFile = File(...),
    pair: str = Form("XAUUSD"),
    mode: str = Form("Balanced"),
):
    api_key = os.getenv("GEMINI_API_KEY")
    if not api_key:
        raise HTTPException(
            status_code=500,
            detail="GEMINI_API_KEY belum diatur pada environment server.",
        )

    norm_pair = pair.strip().upper()
    if norm_pair not in SUPPORTED_PAIRS:
        raise HTTPException(
            status_code=400,
            detail=f"Pair tidak didukung. Gunakan: {', '.join(sorted(SUPPORTED_PAIRS))}",
        )

    mime_type = (image.content_type or "image/png").lower()
    if mime_type not in ALLOWED_MIME:
        raise HTTPException(
            status_code=400,
            detail="Format file harus PNG, JPG, JPEG, atau WEBP.",
        )

    raw_bytes = await image.read()
    if not raw_bytes:
        raise HTTPException(status_code=400, detail="File gambar kosong.")
    if len(raw_bytes) > MAX_IMAGE_BYTES:
        raise HTTPException(status_code=413, detail="Ukuran gambar melebihi batas 10 MB.")

    prompt = (
        f"Anda adalah analis teknikal disiplin untuk instrumen {norm_pair} dengan mode {mode}. "
        "Baca screenshot chart ini untuk analisis teknikal saja (tanpa eksekusi transaksi otomatis). "
        "Evaluasi tren, struktur harga, area support/resistance atau supply/demand, dan manajemen risiko. "
        "Jika setup kurang jelas, pilih NO_TRADE. "
        "Isi field signal (BUY/SELL/NO_TRADE), entry, sl, tp1, tp2, tp3, confidence (0-100), "
        "alasan_teknikal, dan syarat_konfirmasi."
    )

    try:
        client = genai.Client(api_key=api_key)
        response = client.models.generate_content(
            model="gemini-2.5-flash",
            contents=[
                types.Part.from_bytes(data=raw_bytes, mime_type=mime_type),
                prompt,
            ],
            config=types.GenerateContentConfig(
                response_mime_type="application/json",
                response_schema=ChartAnalysisResponse,
                temperature=0.2,
            ),
        )
        return ChartAnalysisResponse.model_validate_json(response.text)
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Gagal menganalisis chart: {exc}")
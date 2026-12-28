import base64, hashlib, hmac, os, threading
from pathlib import Path

import cv2
import numpy as np
from fastapi import Depends, FastAPI, Header, HTTPException, Request
from fastapi.concurrency import run_in_threadpool

MODELS = Path(__file__).parent.parent / "models"
SECRET = os.environ["FACE_SECRET"]

detector = cv2.FaceDetectorYN.create(str(MODELS / "yunet.onnx"), "", (320, 320), 0.9)
recognizer = cv2.FaceRecognizerSF.create(str(MODELS / "sface.onnx"), "")
lock = threading.Lock()  # the OpenCV objects are not thread-safe
VERSION = "-".join(
    hashlib.sha256((MODELS / f).read_bytes()).hexdigest()[:12] for f in ("yunet.onnx", "sface.onnx"))

app = FastAPI(title="BioFusion face matcher")

def authorize(x_service_secret: str = Header("")):
    if not hmac.compare_digest(x_service_secret.encode(), SECRET.encode()):
        raise HTTPException(401)

def reject(code: str, message: str):
    raise HTTPException(422, {"code": code, "message": message})

def embed(data: bytes) -> bytes:
    image = cv2.imdecode(np.frombuffer(data, np.uint8), cv2.IMREAD_COLOR)
    if image is None:
        reject("UNSUPPORTED_INPUT", "Cannot read image")
    scale = min(1.0, 640 / max(image.shape[:2]))
    small = cv2.resize(image, None, fx=scale, fy=scale) if scale < 1 else image
    with lock:
        detector.setInputSize((small.shape[1], small.shape[0]))
        _, faces = detector.detect(small)
        if faces is None:
            reject("NO_SUBJECT", "No face found")
        if len(faces) > 1:
            reject("MULTIPLE_SUBJECTS", "More than one face")
        if min(faces[0][2], faces[0][3]) / scale < 80:
            reject("LOW_QUALITY", "Face is too small")
        aligned = recognizer.alignCrop(small, faces[0])
        gray = cv2.cvtColor(aligned, cv2.COLOR_BGR2GRAY)
        if cv2.Laplacian(gray, cv2.CV_64F).var() < 50:
            reject("LOW_QUALITY", "Image is too blurred")
        if not 40 <= gray.mean() <= 220:
            reject("LOW_QUALITY", "Image is too dark or too bright")
        return recognizer.feature(aligned).astype(np.float32).tobytes()

@app.get("/health")
def health():
    return {"status": "up"}

@app.get("/describe", dependencies=[Depends(authorize)])
def describe():
    return {"modelVersion": VERSION}

@app.post("/extract", dependencies=[Depends(authorize)])
async def extract(request: Request):
    template = await run_in_threadpool(embed, await request.body())
    return {"template": base64.b64encode(template).decode()}

@app.post("/compare", dependencies=[Depends(authorize)])
async def compare(request: Request):
    body = await request.json()
    try:
        probe = np.frombuffer(base64.b64decode(body["probe"], validate=True), np.float32)
        reference = np.frombuffer(base64.b64decode(body["reference"], validate=True), np.float32)
    except (KeyError, ValueError):
        reject("INCOMPATIBLE_TEMPLATE", "Template is invalid")
    if probe.shape != reference.shape or probe.size == 0:
        reject("INCOMPATIBLE_TEMPLATE", "Template dimensions do not match")
    denominator = np.linalg.norm(probe) * np.linalg.norm(reference)
    if denominator == 0:
        reject("INCOMPATIBLE_TEMPLATE", "Template is empty")
    return {"score": float(np.dot(probe, reference) / denominator)}
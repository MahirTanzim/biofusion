from fastapi import FastAPI

app = FastAPI(title="BioFusion face matcher")

@app.get("/health")
def health():
    return {"status": "up"}
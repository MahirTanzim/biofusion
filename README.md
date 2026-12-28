# BioFusion

Biometric enrollment and 1:1 verification (face and fingerprint).
Learning project: thresholds are **uncalibrated**. Use synthetic data only.

| Part | Folder | URL |
| --- | --- | --- |
| Spring Boot API | `backend/` | http://localhost:8080 |
| Face matcher (FastAPI) | `face-matcher-engine/` | http://localhost:8000/health |
| React app | `frontend/` | http://localhost:5173 |
| PostgreSQL (Docker) | `deploy/` | localhost:5433 |

All commands are PowerShell and start from the project root (`D:\biofusion`, or wherever you cloned it).

---

## Daily start

Open Docker Desktop first, then use three terminals.

**Terminal 1: database and face matcher**
```powershell
git pull
docker compose --env-file .env -f deploy/compose.yaml up -d db
cd face-matcher-engine
.\.venv\Scripts\Activate.ps1
uvicorn app.main:app --port 8000 --reload --env-file ../.env
```

**Terminal 2: backend**
```powershell
cd backend
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

**Terminal 3: frontend**
```powershell
cd frontend
npm run dev
```

Open http://localhost:5173.

**Stop:** press `Ctrl+C` in each terminal, then
```powershell
docker compose --env-file .env -f deploy/compose.yaml stop
```

## Full Compose demo

Generate a local TLS certificate, then start every service:

```powershell
.\scripts\generate-certs.ps1
docker compose --env-file .env -f deploy/compose.yaml up --build -d
```

Open https://localhost. The certificate is self-signed and is for local use only.

---

## First-time setup (once on each PC)

### 1. Install
JDK 21, Maven, Node.js LTS, Python 3.13, Docker Desktop, Git, Postman.

### 2. Create `.env` in the project root
It is not in Git, so each PC needs its own. Run this **once**:

```powershell
$b = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
@"
DB_PASSWORD=change-me-local-only
BIOFUSION_DATA_KEY=$([Convert]::ToBase64String($b))
FACE_SECRET=$([guid]::NewGuid().ToString('N'))
"@ | Set-Content .env -Encoding ascii
```

Do **not** run it again on a PC that already has data: a new key cannot decrypt old templates.

### 3. Face matcher and models
```powershell
cd face-matcher-engine
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
mkdir models
$zoo="https://github.com/opencv/opencv_zoo/raw/main/models"
Invoke-WebRequest "$zoo/face_detection_yunet/face_detection_yunet_2023mar.onnx" -OutFile models/yunet.onnx
Invoke-WebRequest "$zoo/face_recognition_sface/face_recognition_sface_2021dec.onnx" -OutFile models/sface.onnx
Get-FileHash models/*.onnx
cd ..
```
Compare the hashes with those on your other PC. They should be identical.

### 4. Frontend
```powershell
cd frontend
npm install
cd ..
```

### 5. First admin account
Each PC has its own database, so create the account on each. Start the backend once with:

```powershell
cd backend
$env:BIOFUSION_BOOTSTRAP_USER="admin"
$env:BIOFUSION_BOOTSTRAP_PASSWORD="choose-12-or-more-characters"
$env:BIOFUSION_BOOTSTRAP_ROLE="ADMIN"
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```
Start the database first (see Daily start). Sign in as admin and create the other users in the app.

---

## Home and office

| Moves through Git | Stays on each PC |
| --- | --- |
| Code, migrations, `requirements.txt`, `package-lock.json` | `.env`, database, `storage/`, models, `.venv`, `node_modules` |

People and enrollments made at home will **not** appear at the office. That is expected.

**Before leaving**
```powershell
git add .
git status
git commit -m "what you did"
git push
```
Check that `.env` is not listed.

**After pulling**, if these files changed:
- `requirements.txt`: run `pip install -r requirements.txt` with the venv active
- `package.json`: run `npm install`
- `pom.xml` or migrations: nothing to do, the backend handles them on start

---

## Tests
Docker must be running.
```powershell
cd backend
mvn test
```

---

## Troubleshooting

| Problem | Fix |
| --- | --- |
| `password authentication failed` | The database keeps the password from its first start. Restore that password, or reset (below). |
| Vite shows `ECONNREFUSED` | The backend is not running. |
| `KeyError: 'FACE_SECRET'` | Start Uvicorn with `--env-file ../.env`. |
| Face matcher unavailable | Check http://localhost:8000/health and that both model files exist. |
| `Activate.ps1` is blocked | Run `Set-ExecutionPolicy -Scope Process RemoteSigned`, then activate again. |
| Flyway `checksum mismatch` | A migration that already ran was edited. Undo the edit and add a new `V<n>__name.sql`. |
| Port already in use | `netstat -ano \| findstr :8080` shows which process holds it. |

### Reset the local database
**This deletes all data on this PC.**
```powershell
docker compose --env-file .env -f deploy/compose.yaml down -v
Remove-Item -Recurse -Force storage
docker compose --env-file .env -f deploy/compose.yaml up -d db
```
Then create the admin account again.

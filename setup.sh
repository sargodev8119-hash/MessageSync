#!/data/data/com.termux/files/usr/bin/bash
set -e

echo "=== MessageSync Setup ==="

mkdir -p server

cat > server/main.py <<'PY'
import os
import time
import secrets
from fastapi import FastAPI, HTTPException, Header
from pydantic import BaseModel

app = FastAPI(title="MessageSync")

sessions = {}
requests = {}

class CreateRequest(BaseModel):
    device_name: str = "Source"

class JoinRequest(BaseModel):
    code: str
    device_name: str = "Viewer"

class ApproveRequest(BaseModel):
    request_id: str

def cleanup():
    now = time.time()
    for code in list(sessions):
        if sessions[code]["expires"] < now:
            del sessions[code]
    for rid in list(requests):
        if requests[rid]["expires"] < now:
            del requests[rid]

@app.get("/")
def home():
    return {"service": "MessageSync", "ready": True}

@app.post("/pair/create")
def create_pair(data: CreateRequest):
    cleanup()
    code = str(secrets.randbelow(900000) + 100000)
    key = secrets.token_urlsafe(32)
    sessions[code] = {
        "key": key,
        "expires": time.time() + 300,
        "device": data.device_name
    }
    return {
        "code": code,
        "source_key": key,
        "expires_in": 300
    }

@app.post("/pair/request")
def join(data: JoinRequest):
    cleanup()
    session = sessions.get(data.code)
    if not session:
        raise HTTPException(404, "Invalid or expired code")

    rid = secrets.token_urlsafe(20)
    requests[rid] = {
        "code": data.code,
        "device": data.device_name[:50],
        "approved": False,
        "token": None,
        "expires": session["expires"]
    }
    return {"request_id": rid, "approval_required": True}

@app.get("/pair/requests")
def pending(x_source_key: str = Header()):
    cleanup()
    for code, session in sessions.items():
        if secrets.compare_digest(session["key"], x_source_key):
            return {
                "requests": [
                    {"request_id": rid, "device": item["device"]}
                    for rid, item in requests.items()
                    if item["code"] == code and not item["approved"]
                ]
            }
    raise HTTPException(403, "Invalid source key")

@app.post("/pair/approve")
def approve(data: ApproveRequest,
            x_source_key: str = Header()):
    cleanup()
    item = requests.get(data.request_id)
    if not item:
        raise HTTPException(404, "Request expired")

    session = sessions.get(item["code"])
    if not session or not secrets.compare_digest(
        session["key"], x_source_key
    ):
        raise HTTPException(403, "Not authorized")

    token = secrets.token_urlsafe(32)
    item["approved"] = True
    item["token"] = token
    return {"approved": True, "pair_token": token}

@app.get("/pair/result/{request_id}")
def result(request_id: str):
    cleanup()
    item = requests.get(request_id)
    if not item:
        raise HTTPException(404, "Request expired")
    if not item["approved"]:
        return {"approved": False}
    return {"approved": True, "pair_token": item["token"]}
PY

cat > server/requirements.txt <<'EOF'
fastapi
uvicorn[standard]
EOF

cat > server/Procfile <<'EOF'
web: uvicorn main:app --host 0.0.0.0 --port $PORT
EOF

cat > server/render.yaml <<'EOF'
services:
  - type: web
    name: messagesync-pairing
    runtime: python
    rootDir: server
    buildCommand: pip install -r requirements.txt
    startCommand: uvicorn main:app --host 0.0.0.0 --port $PORT
EOF

echo
echo "=== Files created ==="
ls -la server
echo
echo "Pairing server files are ready."
echo "Next: deploy server, then connect Android app."

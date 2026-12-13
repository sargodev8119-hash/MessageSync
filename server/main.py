import os
import time
import sqlite3
import secrets
import hashlib
from contextlib import contextmanager

from fastapi import FastAPI, HTTPException, Header
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

app = FastAPI(title="MessageSync Secure Backend")

app.add_middleware(
    CORSMiddleware,
    allow_origins=[
        "https://sargodev8119-hash.github.io"
    ],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)
APP = app

DB = os.getenv("DATABASE_PATH", "messagesync.db")

@contextmanager
def db():
    con = sqlite3.connect(DB, timeout=20)
    con.row_factory = sqlite3.Row
    try:
        yield con
        con.commit()
    finally:
        con.close()

def init_db():
    with db() as c:
        c.executescript("""
        CREATE TABLE IF NOT EXISTS sessions(
            code TEXT PRIMARY KEY,
            source_hash TEXT NOT NULL,
            device TEXT,
            expires INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS requests(
            id TEXT PRIMARY KEY,
            code TEXT NOT NULL,
            device TEXT,
            approved INTEGER DEFAULT 0,
            pair_token TEXT,
            expires INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS pairs(
            token_hash TEXT PRIMARY KEY,
            active INTEGER DEFAULT 1,
            created INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS sync_data(
            token_hash TEXT PRIMARY KEY,
            payload TEXT NOT NULL,
            updated INTEGER NOT NULL
        );
        """)

init_db()

def digest(value):
    return hashlib.sha256(value.encode()).hexdigest()

def get_pair(token):
    if not token or len(token) > 512:
        raise HTTPException(401, "Invalid pair token")
    key = digest(token)
    with db() as c:
        row = c.execute(
            "SELECT active FROM pairs WHERE token_hash=?", (key,)
        ).fetchone()
    if not row or not row["active"]:
        raise HTTPException(403, "Pair is inactive")
    return key

class Device(BaseModel):
    device_name: str = Field(default="Android", max_length=80)

class Join(BaseModel):
    code: str = Field(min_length=6, max_length=6)
    device_name: str = Field(default="Viewer Android", max_length=80)

class Approval(BaseModel):
    request_id: str

class Upload(BaseModel):
    pair_token: str
    encrypted_payload: str = Field(min_length=1, max_length=500000)

class Token(BaseModel):
    pair_token: str

@app.get("/")
def root():
    return {"service":"MessageSync","ready":True}

@app.get("/health")
def health():
    with db() as c:
        active = c.execute(
            "SELECT COUNT(*) n FROM pairs WHERE active=1"
        ).fetchone()["n"]
        records = c.execute(
            "SELECT COUNT(*) n FROM sync_data"
        ).fetchone()["n"]
    return {
        "service":"MessageSync",
        "status":"online",
        "pairing":"available",
        "active_pairs":active,
        "encrypted_sync_records":records,
        "storage":"sqlite",
        "message_sync":"available"
    }

@app.post("/pair/create")
def create(data: Device):
    code = str(secrets.randbelow(900000) + 100000)
    source_key = secrets.token_urlsafe(32)
    expires = int(time.time()) + 300
    with db() as c:
        c.execute("DELETE FROM sessions WHERE expires < ?", (int(time.time()),))
        c.execute(
            "INSERT INTO sessions VALUES(?,?,?,?)",
            (code, digest(source_key), data.device_name, expires)
        )
    return {
        "code":code,
        "source_key":source_key,
        "expires_in":300
    }

@app.post("/pair/request")
def join(data: Join):
    now = int(time.time())
    with db() as c:
        session = c.execute(
            "SELECT * FROM sessions WHERE code=? AND expires>?",
            (data.code, now)
        ).fetchone()
        if not session:
            raise HTTPException(404, "Invalid or expired code")
        rid = secrets.token_urlsafe(20)
        c.execute(
            "INSERT INTO requests(id,code,device,expires) VALUES(?,?,?,?)",
            (rid, data.code, data.device_name, now + 300)
        )
    return {"request_id":rid,"approval_required":True}

@app.get("/pair/requests")
def pending(x_source_key: str = Header(default="", alias="X-Source-Key")):
    now = int(time.time())
    with db() as c:
        sessions = c.execute(
            "SELECT code FROM sessions WHERE source_hash=? AND expires>?",
            (digest(x_source_key), now)
        ).fetchall()
        if not sessions:
            raise HTTPException(403, "Invalid source key")
        result = []
        for s in sessions:
            rows = c.execute(
                """SELECT id,device FROM requests
                   WHERE code=? AND approved=0 AND expires>?""",
                (s["code"], now)
            ).fetchall()
            result.extend([
                {"request_id":r["id"],"device":r["device"]}
                for r in rows
            ])
    return {"requests":result}

@app.post("/pair/approve")
def approve(data: Approval, x_source_key: str = Header(default="", alias="X-Source-Key")):
    now = int(time.time())
    with db() as c:
        req = c.execute(
            "SELECT * FROM requests WHERE id=? AND expires>?",
            (data.request_id, now)
        ).fetchone()
        if not req:
            raise HTTPException(404, "Request expired")
        session = c.execute(
            "SELECT * FROM sessions WHERE code=? AND expires>?",
            (req["code"], now)
        ).fetchone()
        if not session or not secrets.compare_digest(
            session["source_hash"], digest(x_source_key)
        ):
            raise HTTPException(403, "Not authorized")
        token = secrets.token_urlsafe(32)
        c.execute(
            "INSERT INTO pairs VALUES(?,1,?)",
            (digest(token), now)
        )
        c.execute(
            "UPDATE requests SET approved=1,pair_token=? WHERE id=?",
            (token, data.request_id)
        )
    return {"approved":True,"pair_token":token}

@app.get("/pair/result/{request_id}")
def result(request_id: str):
    with db() as c:
        row = c.execute(
            "SELECT * FROM requests WHERE id=? AND expires>?",
            (request_id, int(time.time()))
        ).fetchone()
    if not row:
        raise HTTPException(404, "Request expired")
    return {
        "approved":bool(row["approved"]),
        "pair_token":row["pair_token"]
    }

@app.post("/sync/upload")
def upload(data: Upload):
    key = get_pair(data.pair_token)
    with db() as c:
        c.execute("""
            INSERT INTO sync_data(token_hash,payload,updated)
            VALUES(?,?,?)
            ON CONFLICT(token_hash) DO UPDATE SET
            payload=excluded.payload, updated=excluded.updated
        """, (key, data.encrypted_payload, int(time.time())))
    return {"saved":True,"encrypted":True}

@app.post("/sync/messages")
def messages(data: Token):
    key = get_pair(data.pair_token)
    with db() as c:
        row = c.execute(
            "SELECT payload,updated FROM sync_data WHERE token_hash=?",
            (key,)
        ).fetchone()
    if not row:
        return {"available":False,"messages":None}
    return {
        "available":True,
        "encrypted_payload":row["payload"],
        "updated":row["updated"]
    }

@app.post("/sync/stop")
def stop(data: Token):
    key = get_pair(data.pair_token)
    with db() as c:
        c.execute(
            "UPDATE pairs SET active=0 WHERE token_hash=?", (key,)
        )
        c.execute(
            "DELETE FROM sync_data WHERE token_hash=?", (key,)
        )
    return {"stopped":True}


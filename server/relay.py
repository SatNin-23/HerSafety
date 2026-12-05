#!/usr/bin/env python3
"""
Haven Safety • Real-Time Telemetry & Evidence Cloud Relay
Lightweight zero-dependency HTTP server for live guardian tracking and audio sync.
"""

import http.server
import json
import os
import sys
import time

PORT = 8080
BASE_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_DIR = os.path.abspath(os.path.join(BASE_DIR, ".."))
EVIDENCE_DIR = os.path.join(BASE_DIR, "evidence")
os.makedirs(EVIDENCE_DIR, exist_ok=True)

def get_latest_evidence_file():
    if os.path.exists(EVIDENCE_DIR):
        files = [f for f in os.listdir(EVIDENCE_DIR) if f.endswith('.m4a') and os.path.getsize(os.path.join(EVIDENCE_DIR, f)) > 100]
        if files:
            files.sort(key=lambda x: os.path.getmtime(os.path.join(EVIDENCE_DIR, x)), reverse=True)
            return files[0]
    return None

DATA_FILE = os.path.join(BASE_DIR, "sessions.json")
def load_sessions():
    if os.path.exists(DATA_FILE):
        try:
            with open(DATA_FILE, "r") as f:
                return json.load(f)
        except Exception:
            pass
    return {}

def save_sessions():
    try:
        with open(DATA_FILE, "w") as f:
            json.dump(latest_sessions, f)
    except Exception:
        pass

# In-memory and persisted latest telemetry storage
latest_sessions = load_sessions()

class HavenRelayHandler(http.server.SimpleHTTPRequestHandler):
    def end_headers(self):
        self.send_header('Access-Control-Allow-Origin', '*')
        self.send_header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS, PUT')
        self.send_header('Access-Control-Allow-Headers', 'Content-Type, apikey, Authorization, Prefer')
        super().end_headers()

    def do_OPTIONS(self):
        self.send_response(200)
        self.end_headers()

    def do_HEAD(self):
        self.do_GET(head_only=True)

    def do_GET(self, head_only=False):
        if self.path.startswith('/api/ping'):
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.end_headers()
            if not head_only:
                self.wfile.write(b'{"status":"ok","message":"HerSafety Cloud Relay Online"}')
            return

        if self.path.startswith('/api/telemetry'):
            session_id = "HERSAFETY-LIVE"
            if 'session=' in self.path:
                session_id = self.path.split('session=')[1].split('&')[0]

            latest_file = get_latest_evidence_file()
            default_evidence = f"/evidence/{latest_file}" if latest_file else None

            data = latest_sessions.get(session_id, {
                "sessionId": session_id,
                "latitude": 37.4225,
                "longitude": -122.0835,
                "accuracy": 5.0,
                "battery": 95,
                "status": "SAFE_STANDBY",
                "timestamp": int(time.time() * 1000)
            })

            if default_evidence and "latestEvidenceUrl" not in data:
                data["latestEvidenceUrl"] = default_evidence

            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.end_headers()
            if not head_only:
                self.wfile.write(json.dumps(data).encode('utf-8'))
            return

        if self.path.startswith('/tracker.html') or self.path == '/':
            html_file = os.path.join(PROJECT_DIR, "web", "tracker.html")
            if os.path.exists(html_file):
                self.send_response(200)
                self.send_header('Content-Type', 'text/html; charset=utf-8')
                self.send_header('Cache-Control', 'no-cache, no-store, must-revalidate')
                self.end_headers()
                if not head_only:
                    with open(html_file, 'rb') as f:
                        self.wfile.write(f.read())
                return

        if self.path.startswith('/evidence/'):
            filename = os.path.basename(self.path.split('?')[0])
            filepath = os.path.join(EVIDENCE_DIR, filename)
            if not os.path.exists(filepath):
                self.send_response(404)
                self.end_headers()
                return

            filesize = os.path.getsize(filepath)
            range_header = self.headers.get('Range')

            if range_header and range_header.startswith('bytes='):
                try:
                    ranges = range_header.split('=')[1].split('-')
                    start = int(ranges[0]) if ranges[0] else 0
                    end = int(ranges[1]) if ranges[1] else filesize - 1
                    end = min(end, filesize - 1)
                    length = end - start + 1

                    self.send_response(206)
                    self.send_header('Content-Type', 'audio/mp4')
                    self.send_header('Content-Range', f'bytes {start}-{end}/{filesize}')
                    self.send_header('Content-Length', str(length))
                    self.send_header('Accept-Ranges', 'bytes')
                    self.end_headers()

                    if not head_only:
                        with open(filepath, 'rb') as f:
                            f.seek(start)
                            self.wfile.write(f.read(length))
                    return
                except Exception:
                    pass

            self.send_response(200)
            self.send_header('Content-Type', 'audio/mp4')
            self.send_header('Accept-Ranges', 'bytes')
            self.send_header('Content-Length', str(filesize))
            self.end_headers()
            if not head_only:
                with open(filepath, 'rb') as f:
                    self.wfile.write(f.read())
            return

        super().do_GET()

    def do_POST(self):
        if self.path.startswith('/api/telemetry'):
            content_length = int(self.headers.get('Content-Length', 0))
            body = self.rfile.read(content_length).decode('utf-8')
            try:
                data = json.loads(body)
                session_id = data.get('sessionId', 'HERSAFETY-LIVE')
                latest_sessions[session_id] = data
                save_sessions()
                print(f"[TELEMETRY] Session={session_id} Lat={data.get('latitude')} Lng={data.get('longitude')} Status={data.get('status')}")
                self.send_response(200)
                self.send_header('Content-Type', 'application/json')
                self.end_headers()
                self.wfile.write(b'{"status":"received"}')
            except Exception as e:
                self.send_response(400)
                self.end_headers()
                self.wfile.write(str(e).encode('utf-8'))
            return

        if self.path.startswith('/api/upload'):
            content_type = self.headers.get('Content-Type', '')
            content_length = int(self.headers.get('Content-Length', 0))
            raw_body = self.rfile.read(content_length)

            filename = f"audio_evidence_{int(time.time())}.m4a"
            session_id = "HERSAFETY-LIVE"
            clean_audio = raw_body

            # Parse multipart boundary if present
            if 'boundary=' in content_type:
                boundary = content_type.split('boundary=')[1].strip()
                boundary_bytes = ('--' + boundary).encode('utf-8')
                parts = raw_body.split(boundary_bytes)
                for part in parts:
                    if b'filename="' in part:
                        # Extract filename
                        try:
                            fname_part = part.split(b'filename="')[1].split(b'"')[0]
                            filename = fname_part.decode('utf-8', errors='ignore')
                        except Exception:
                            pass
                        # Extract binary body after double CRLF
                        header_end = part.find(b"\r\n\r\n")
                        if header_end != -1:
                            clean_audio = part[header_end + 4:].rstrip(b"\r\n-")
                    elif b'name="sessionId"' in part:
                        try:
                            s_body = part.split(b"\r\n\r\n")[1].rstrip(b"\r\n-")
                            session_id = s_body.decode('utf-8', errors='ignore').strip()
                        except Exception:
                            pass

            if 'filename=' in self.path:
                filename = self.path.split('filename=')[1].split('&')[0]

            filepath = os.path.join(EVIDENCE_DIR, filename)
            with open(filepath, 'wb') as f:
                f.write(clean_audio)

            # Link evidence to active session telemetry
            if session_id not in latest_sessions:
                latest_sessions[session_id] = {
                    "sessionId": session_id,
                    "latitude": 12.9716,
                    "longitude": 77.5946,
                    "status": "SAFE_STANDBY",
                    "battery": 100,
                    "timestamp": int(time.time() * 1000)
                }
            latest_sessions[session_id]["latestEvidenceUrl"] = f"/evidence/{filename}"
            save_sessions()

            print(f"[EVIDENCE UPLOAD] Saved {filename} ({len(clean_audio)} bytes) for Session={session_id}")
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.end_headers()
            resp = json.dumps({"status": "saved", "url": f"/evidence/{filename}", "size": len(clean_audio)})
            self.wfile.write(resp.encode('utf-8'))
            return

        self.send_response(404)
        self.end_headers()

if __name__ == '__main__':
    server = http.server.ThreadingHTTPServer(('0.0.0.0', PORT), HavenRelayHandler)
    print(f"🚀 HerSafety Cloud Relay running on http://0.0.0.0:{PORT}")
    print(f"📱 Android Emulator Endpoint: http://10.0.2.2:{PORT}")
    print(f"🌐 Guardian Live Radar: http://localhost:{PORT}/tracker.html")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping relay...")

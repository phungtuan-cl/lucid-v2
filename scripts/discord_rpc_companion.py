#!/usr/bin/env python3
"""LAN companion that forwards Lucid Player state to Discord desktop RPC."""

from __future__ import annotations

import hmac
import json
import logging
import os
import secrets
import socket
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

CLIENT_ID = os.environ.get("DISCORD_CLIENT_ID", "").strip()
PORT = int(os.environ.get("LUCID_RPC_PORT", "46321"))
LARGE_IMAGE_KEY = os.environ.get("DISCORD_LARGE_IMAGE_KEY", "").strip()
SMALL_IMAGE_KEY = os.environ.get("DISCORD_SMALL_IMAGE_KEY", "").strip()
MAX_BODY_BYTES = 16_384
MIN_UPDATE_INTERVAL_SECONDS = 15.1
LOG = logging.getLogger("lucid-discord-rpc")
_UNSET = object()


def _token_file() -> Path:
    directory = Path.home() / ".lucid-discord-rpc"
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    try:
        directory.chmod(0o700)
    except OSError:
        pass
    return directory / "pairing.token"


def load_pairing_token() -> str:
    path = _token_file()
    if path.exists():
        token = path.read_text(encoding="utf-8").strip()
        if token:
            try:
                path.chmod(0o600)
            except OSError:
                pass
            return token
    token = secrets.token_urlsafe(32)
    path.write_text(token + "\n", encoding="utf-8")
    try:
        path.chmod(0o600)
    except OSError:
        pass
    return token


def build_activity(
    payload: dict[str, Any],
    now_ms: int | None = None,
    large_image_key: str = LARGE_IMAGE_KEY,
    small_image_key: str = SMALL_IMAGE_KEY,
) -> dict[str, Any] | None:
    event = payload.get("event")
    if event == "stopped" or not payload.get("enabled", False):
        return None
    if event == "paused" and not payload.get("show_when_paused", False):
        return None
    if event not in ("playing", "paused"):
        raise ValueError("Unsupported playback event")

    title = _clean_text(payload.get("title"), 128)
    artist = _clean_text(payload.get("artist"), 128)
    album = _clean_text(payload.get("album"), 128)
    if not title:
        raise ValueError("Track title is required")

    status_line = payload.get("status_line", "artist")
    status_fields = {
        "artist": (artist, 1),
        "title": (title, 2),
        "album": (album or artist, 1),
    }
    if status_line not in status_fields:
        raise ValueError("Unsupported status line")
    displayed_text, display_type = status_fields[status_line]

    activity: dict[str, Any] = {
        "activity_type": 2,
        "status_display_type": display_type,
        "details": title if display_type == 1 else displayed_text,
        "state": displayed_text if display_type == 1 else artist,
    }
    if event == "paused":
        if display_type == 1:
            activity["state"] = f"Paused · {displayed_text}"[:128]
        else:
            activity["details"] = f"Paused · {displayed_text}"[:128]
    elif payload.get("show_progress", False):
        duration_ms = _bounded_ms(payload.get("duration_ms"))
        position_ms = min(_bounded_ms(payload.get("position_ms")), duration_ms)
        if duration_ms > 0:
            now = int(time.time() * 1000) if now_ms is None else now_ms
            activity["start"] = now - position_ms
            activity["end"] = now + duration_ms - position_ms

    if payload.get("show_artwork", False) and large_image_key:
        activity["large_image"] = large_image_key
        activity["large_text"] = title
    if payload.get("show_artist_badge", False) and small_image_key:
        activity["small_image"] = small_image_key
        activity["small_text"] = artist
    return activity


def _clean_text(value: Any, limit: int) -> str:
    if not isinstance(value, str):
        return ""
    return " ".join(value.replace("\x00", "").split())[:limit]


def _bounded_ms(value: Any) -> int:
    if isinstance(value, bool):
        return 0
    try:
        number = int(value)
    except (TypeError, ValueError):
        return 0
    return min(max(number, 0), 86_400_000)


class PresenceController:
    def __init__(self) -> None:
        self._client: Any | None = None
        self._client_lock = threading.Lock()
        self._condition = threading.Condition()
        self._pending: dict[str, Any] | None | object = _UNSET
        self._last_update: float | None = None
        self._stopping = False
        threading.Thread(target=self._run, name="discord-presence", daemon=True).start()

    def submit(self, activity: dict[str, Any] | None) -> None:
        with self._condition:
            self._pending = activity
            self._condition.notify()

    def connected(self) -> bool:
        self._get_client()
        with self._client_lock:
            return self._client is not None

    def close(self) -> None:
        with self._condition:
            self._stopping = True
            self._condition.notify_all()
        with self._client_lock:
            if self._client is not None:
                self._client.close()
                self._client = None

    def _get_client(self) -> Any:
        if not CLIENT_ID:
            raise RuntimeError("Set DISCORD_CLIENT_ID to your Discord application ID")
        with self._client_lock:
            if self._client is None:
                from pypresence import Presence

                client = Presence(CLIENT_ID)
                client.connect()
                self._client = client
            return self._client

    def _run(self) -> None:
        while True:
            with self._condition:
                while self._pending is _UNSET and not self._stopping:
                    self._condition.wait()
                if self._stopping:
                    return
                delay = 0.0 if self._last_update is None else (
                    MIN_UPDATE_INTERVAL_SECONDS - (time.monotonic() - self._last_update)
                )
                if delay > 0:
                    self._condition.wait(timeout=delay)
                    continue
                activity = self._pending
                self._pending = _UNSET

            try:
                client = self._get_client()
                with self._client_lock:
                    if activity is None:
                        client.clear()
                    else:
                        from pypresence import ActivityType, StatusDisplayType

                        values = dict(activity)
                        values["activity_type"] = ActivityType(values["activity_type"])
                        values["status_display_type"] = StatusDisplayType(
                            values["status_display_type"]
                        )
                        client.update(**values)
                with self._condition:
                    self._last_update = time.monotonic()
            except Exception:
                LOG.exception("Discord RPC update failed")
                with self._client_lock:
                    self._client = None
                with self._condition:
                    if self._pending is _UNSET:
                        self._pending = activity
                    self._condition.wait(timeout=5.0)


class CompanionHandler(BaseHTTPRequestHandler):
    server_version = "LucidDiscordRPC/1.0"
    token = ""
    controller: PresenceController

    def do_GET(self) -> None:
        if self.path != "/health":
            self._reply(404, {"error": "Not found"})
            return
        if not self._authorized():
            self._reply(401, {"error": "Unauthorized"})
            return
        try:
            connected = self.controller.connected()
        except Exception as error:
            self._reply(503, {"ok": False, "error": str(error)})
            return
        self._reply(200, {"ok": True, "discord_connected": connected})

    def do_POST(self) -> None:
        if self.path != "/activity":
            self._reply(404, {"error": "Not found"})
            return
        if not self._authorized():
            self._reply(401, {"error": "Unauthorized"})
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if length <= 0 or length > MAX_BODY_BYTES:
                raise ValueError("Invalid request size")
            payload = json.loads(self.rfile.read(length))
            if not isinstance(payload, dict):
                raise ValueError("JSON object required")
            activity = build_activity(payload)
        except (ValueError, json.JSONDecodeError) as error:
            self._reply(400, {"error": str(error)})
            return
        self.controller.submit(activity)
        self._reply(202, {"ok": True})

    def log_message(self, fmt: str, *args: Any) -> None:
        LOG.info("%s - %s", self.client_address[0], fmt % args)

    def _authorized(self) -> bool:
        supplied = self.headers.get("Authorization", "")
        expected = f"Bearer {self.token}"
        return hmac.compare_digest(supplied, expected)

    def _reply(self, status: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)


def _lan_ipv4() -> str:
    probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        probe.connect(("192.0.2.1", 80))
        return probe.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        probe.close()


def main() -> None:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    if not CLIENT_ID:
        raise SystemExit("Set DISCORD_CLIENT_ID to your Discord application ID first.")
    if not 1 <= PORT <= 65535:
        raise SystemExit("LUCID_RPC_PORT must be between 1 and 65535.")

    controller = PresenceController()
    token = load_pairing_token()
    handler = type(
        "LucidCompanionHandler",
        (CompanionHandler,),
        {"token": token, "controller": controller},
    )
    server = ThreadingHTTPServer(("0.0.0.0", PORT), handler)
    server.daemon_threads = True
    print(f"Companion listening on {_lan_ipv4()}:{PORT}")
    print(f"Pairing token: {token}")
    print("Keep this token private; do not port-forward this port.")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping companion.")
    finally:
        server.shutdown()
        server.server_close()
        controller.close()


if __name__ == "__main__":
    main()

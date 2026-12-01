"""Shared HTTP fetch helpers with SSL tolerance and chunked-transfer recovery."""

from __future__ import annotations

import http.client
import http.cookiejar
import json
import ssl
import urllib.error
import urllib.request
from typing import Any

from models import DEFAULT_USER_AGENT

_SSL_CONTEXT = ssl.create_default_context()
_SSL_CONTEXT.check_hostname = False
_SSL_CONTEXT.verify_mode = ssl.CERT_NONE


def fetch_raw(
    url: str,
    *,
    headers: dict[str, str] | None = None,
    data: bytes | None = None,
    timeout: float = 15.0,
    max_bytes: int = 4_000_000,
    opener: urllib.request.OpenerDirector | None = None,
) -> tuple[int | None, dict[str, str], bytes, str | None]:
    """Fetches raw bytes cleanly, tolerating server IncompleteRead on chunked streams."""
    hdrs = {
        "User-Agent": DEFAULT_USER_AGENT,
        "Accept": "*/*",
        "Accept-Encoding": "identity",
        "Connection": "close",
    }
    if headers:
        hdrs.update(headers)
    req = urllib.request.Request(url, data=data, headers=hdrs)
    try:
        resp = (
            opener.open(req, timeout=timeout)
            if opener is not None
            else urllib.request.urlopen(req, timeout=timeout, context=_SSL_CONTEXT)
        )
        with resp:
            status = getattr(resp, "status", 200)
            resp_headers = dict(resp.headers)
            try:
                raw = resp.read(max_bytes)
            except http.client.IncompleteRead as exc:
                raw = exc.partial[:max_bytes]
            return status, resp_headers, raw, None
    except urllib.error.HTTPError as exc:
        try:
            raw = exc.read(65536)
        except Exception:
            raw = b""
        return exc.code, dict(exc.headers), raw, f"HTTP_{exc.code}"
    except Exception as exc:
        return None, {}, b"", repr(exc)


def fetch_text(
    url: str,
    *,
    headers: dict[str, str] | None = None,
    data: bytes | None = None,
    timeout: float = 15.0,
    max_bytes: int = 4_000_000,
    opener: urllib.request.OpenerDirector | None = None,
) -> tuple[int | None, str, str | None]:
    """Fetches decoded UTF-8 text from an HTTP/HTTPS endpoint."""
    status, _, raw, err = fetch_raw(
        url,
        headers=headers,
        data=data,
        timeout=timeout,
        max_bytes=max_bytes,
        opener=opener,
    )
    return status, raw.decode("utf-8", "replace"), err


def fetch_json(
    url: str,
    *,
    headers: dict[str, str] | None = None,
    data: bytes | None = None,
    timeout: float = 15.0,
    opener: urllib.request.OpenerDirector | None = None,
) -> tuple[int | None, Any, str | None]:
    """Fetches and decodes JSON payload from an endpoint."""
    status, text, err = fetch_text(
        url,
        headers=headers,
        data=data,
        timeout=timeout,
        opener=opener,
    )
    if err and not text:
        return status, None, err
    try:
        return status, json.loads(text), err
    except json.JSONDecodeError as exc:
        return status, None, f"JSON_ERROR:{exc.msg}"


def new_cookie_opener() -> urllib.request.OpenerDirector:
    """Creates a cookie-persisting HTTPS opener for stateful municipal portals."""
    jar = http.cookiejar.CookieJar()
    return urllib.request.build_opener(
        urllib.request.HTTPCookieProcessor(jar),
        urllib.request.HTTPSHandler(context=_SSL_CONTEXT),
    )

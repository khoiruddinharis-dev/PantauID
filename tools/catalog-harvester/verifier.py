"""Strict HTTP live-stream verification gate with per-host rate limiting."""

from __future__ import annotations

import socket
import ssl
import threading
import time
import urllib.error
import urllib.request
from collections import defaultdict, deque
from concurrent.futures import ThreadPoolExecutor, as_completed
from urllib.parse import urlsplit

from models import CatalogEntry, DEFAULT_USER_AGENT, PortalStats, VerifyResult

_SSL_CONTEXT = ssl.create_default_context()
_SSL_CONTEXT.check_hostname = False
_SSL_CONTEXT.verify_mode = ssl.CERT_NONE

_TRANSIENT_REASONS = frozenset({"HTTP_502", "HTTP_503", "EMPTY_BODY"})


def verify_single_url(
    url: str,
    protocol: str,
    referer: str | None = None,
    user_agent: str = DEFAULT_USER_AGENT,
    timeout: float = 8.0,
) -> VerifyResult:
    """Verifies a single stream URL live via HTTP GET according to its protocol."""
    headers = {
        "User-Agent": user_agent or DEFAULT_USER_AGENT,
        "Accept": "*/*",
        "Accept-Encoding": "identity",
        "Connection": "close",
    }
    if referer:
        headers["Referer"] = referer

    req = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=timeout, context=_SSL_CONTEXT) as resp:
            status = getattr(resp, "status", 200)
            content_type = (resp.headers.get("Content-Type") or "").lower()
            final_url = resp.geturl()
            if status != 200:
                return VerifyResult(False, status, f"HTTP_{status}", content_type, final_url)

            proto = protocol.upper()
            if proto == "MJPEG":
                chunk = resp.read1(512)
                if "multipart/x-mixed-replace" in content_type or content_type.startswith("image/"):
                    return VerifyResult(True, status, "MJPEG_200", content_type, final_url)
                if len(chunk) > 0 and content_type.startswith("text/html"):
                    return VerifyResult(False, status, "NON_MEDIA_HTML", content_type, final_url)
                return VerifyResult(False, status, f"BAD_CT_{content_type or 'none'}", content_type, final_url)

            if proto == "SNAPSHOT":
                chunk = resp.read1(4096)
                if content_type.startswith("image/") and len(chunk) >= 64:
                    return VerifyResult(True, status, "SNAPSHOT_200", content_type, final_url)
                if b"<html" in chunk.lower() or "text/html" in content_type:
                    return VerifyResult(False, status, "NON_MEDIA_HTML", content_type, final_url)
                return VerifyResult(False, status, f"BAD_SNAPSHOT_{content_type or 'empty'}", content_type, final_url)

            chunks: list[bytes] = []
            total = 0
            for _ in range(4):
                part = resp.read1(4096)
                if not part:
                    break
                chunks.append(part)
                total += len(part)
                if b"#EXTM3U" in b"".join(chunks) or total >= 8192:
                    break
            raw = b"".join(chunks)
            text = raw.decode("utf-8", "replace")
            stripped = text.lstrip()
            if len(raw) == 0:
                return VerifyResult(False, status, "EMPTY_BODY", content_type, final_url)
            if stripped.startswith("<!") or "<html" in stripped[:300].lower():
                return VerifyResult(False, status, "NON_MEDIA_HTML", content_type, final_url)
            if "#EXTM3U" in text:
                return VerifyResult(True, status, "HLS_200", content_type, final_url)
            return VerifyResult(False, status, "MISSING_EXTM3U", content_type, final_url)

    except urllib.error.HTTPError as exc:
        return VerifyResult(False, exc.code, f"HTTP_{exc.code}")
    except urllib.error.URLError as exc:
        reason = exc.reason
        if isinstance(reason, socket.gaierror) or "getaddrinfo" in repr(reason):
            return VerifyResult(False, None, "DNS_ERROR")
        if isinstance(reason, TimeoutError) or "timed out" in repr(reason).lower():
            return VerifyResult(False, None, "TIMEOUT")
        if "ssl" in repr(reason).lower():
            return VerifyResult(False, None, "SSL_ERROR")
        return VerifyResult(False, None, "CONN_ERROR")
    except TimeoutError:
        return VerifyResult(False, None, "TIMEOUT")
    except ssl.SSLError:
        return VerifyResult(False, None, "SSL_ERROR")
    except OSError:
        return VerifyResult(False, None, "CONN_ERROR")


def _interleave_by_host(entries: list[CatalogEntry]) -> list[CatalogEntry]:
    """Round-robins candidates across hosts so worker threads never stampede one origin."""
    buckets: dict[str, deque[CatalogEntry]] = defaultdict(deque)
    for entry in entries:
        host = urlsplit(entry.stream_url).netloc.lower()
        buckets[host].append(entry)
    ordered: list[CatalogEntry] = []
    hosts = list(buckets.keys())
    while hosts:
        next_hosts: list[str] = []
        for host in hosts:
            q = buckets[host]
            if q:
                ordered.append(q.popleft())
            if q:
                next_hosts.append(host)
        hosts = next_hosts
    return ordered


def verify_candidates_batch(
    candidates: list[CatalogEntry],
    stats_by_portal: dict[str, PortalStats],
    max_workers: int = 32,
    https_only: bool = True,
    max_per_host: int = 10,
) -> list[CatalogEntry]:
    """Verifies candidate entries concurrently with per-host throttling & 1x transient retry."""
    seen_urls: set[str] = set()
    to_verify: list[CatalogEntry] = []

    for entry in candidates:
        stats = stats_by_portal.get(entry.source_portal)
        if https_only and not entry.stream_url.lower().startswith("https://"):
            if stats:
                stats.cleartext_skipped_count += 1
            continue
        url_key = entry.stream_url.lower()
        if url_key in seen_urls:
            if stats:
                stats.duplicate_skipped_count += 1
            continue
        seen_urls.add(url_key)
        to_verify.append(entry)

    interleaved = _interleave_by_host(to_verify)
    host_locks: dict[str, threading.BoundedSemaphore] = {}
    lock_guard = threading.Lock()

    def get_host_sem(url: str) -> threading.BoundedSemaphore:
        host = urlsplit(url).netloc.lower()
        limit = 3 if "jasamarga" in host else max_per_host
        with lock_guard:
            sem = host_locks.get(host)
            if sem is None:
                sem = threading.BoundedSemaphore(limit)
                host_locks[host] = sem
            return sem

    def verify_with_limit(entry: CatalogEntry) -> VerifyResult:
        host = urlsplit(entry.stream_url).netloc.lower()
        req_timeout = 8.0 if "jasamarga" in host or "mux.dev" in host else 5.0
        sem = get_host_sem(entry.stream_url)
        with sem:
            res = verify_single_url(
                entry.stream_url,
                entry.protocol,
                entry.referer_header,
                entry.user_agent_header,
                req_timeout,
            )
            if not res.ok and res.reason in _TRANSIENT_REASONS:
                time.sleep(0.35)
                res = verify_single_url(
                    entry.stream_url,
                    entry.protocol,
                    entry.referer_header,
                    entry.user_agent_header,
                    req_timeout,
                )
            return res

    live_entries: list[CatalogEntry] = []
    done_count = 0
    total_count = len(interleaved)
    with ThreadPoolExecutor(max_workers=max_workers) as executor:
        future_map = {executor.submit(verify_with_limit, entry): entry for entry in interleaved}
        for future in as_completed(future_map):
            entry = future_map[future]
            stats = stats_by_portal.get(entry.source_portal)
            result = future.result()
            done_count += 1
            if result.ok:
                live_entries.append(entry)
                if stats:
                    stats.verified_live_count += 1
                    if entry.coords_estimated:
                        stats.missing_coords_count += 1
            else:
                if stats:
                    stats.record_failure(result.reason)
            if done_count % 200 == 0 or done_count == total_count:
                print(f"      Verified {done_count}/{total_count} (live={len(live_entries)})", flush=True)

    order_lookup = {entry.stream_url: idx for idx, entry in enumerate(to_verify)}
    live_entries.sort(key=lambda item: order_lookup.get(item.stream_url, 10**9))

    used_ids: set[str] = set()
    for entry in live_entries:
        base_id = entry.id
        candidate_id = base_id
        suffix = 2
        while candidate_id in used_ids:
            candidate_id = f"{base_id}-{suffix}"
            suffix += 1
        entry.id = candidate_id
        used_ids.add(candidate_id)

    return live_entries

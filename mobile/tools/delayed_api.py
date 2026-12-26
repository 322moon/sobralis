"""A local proxy for demonstrating request timeouts against the real Sobralis API."""

import argparse
import http.client
import json
import os
import signal
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--listen", type=int, default=8081)
    parser.add_argument("--upstream", type=int, default=8080)
    parser.add_argument("--delay", type=float, default=12)
    args = parser.parse_args()
    slow_feed = True

    def toggle_delay(_signal, _frame):
        nonlocal slow_feed
        slow_feed = not slow_feed
        print(f"Feed delay: {'on' if slow_feed else 'off'}", flush=True)

    class Proxy(BaseHTTPRequestHandler):
        def forward(self):
            path = urlsplit(self.path)
            if path.scheme or path.netloc or not path.path.startswith("/api/v1/"):
                self.send_error(404)
                return

            length = int(self.headers.get("Content-Length", "0"))
            if not 0 <= length <= 128_000:
                self.send_error(413)
                return
            body = self.rfile.read(length) if length else None
            headers = {
                name: self.headers[name]
                for name in ("Accept", "Content-Type", "Authorization", "Idempotency-Key", "X-Correlation-ID")
                if name in self.headers
            }
            upstream = http.client.HTTPConnection("127.0.0.1", args.upstream, timeout=15)
            try:
                upstream.request(self.command, self.path, body, headers)
                response = upstream.getresponse()
                status = response.status
                content_type = response.getheader("Content-Type")
                payload = response.read()
            except (OSError, http.client.HTTPException):
                status = 503
                content_type = "application/problem+json"
                payload = json.dumps({"detail": "Backend is unavailable", "code": "SERVICE_UNAVAILABLE"}).encode()
            finally:
                upstream.close()

            if slow_feed and self.command == "GET" and path.path == "/api/v1/events":
                time.sleep(args.delay)
            try:
                self.send_response(status)
                if content_type:
                    self.send_header("Content-Type", content_type)
                self.send_header("Content-Length", str(len(payload)))
                self.end_headers()
                self.wfile.write(payload)
            except (BrokenPipeError, ConnectionResetError):
                pass

        do_GET = forward
        do_POST = forward
        do_PATCH = forward

    signal.signal(signal.SIGUSR1, toggle_delay)
    with ThreadingHTTPServer(("127.0.0.1", args.listen), Proxy) as server:
        print(f"Local API proxy listening on port {args.listen}. Run kill -USR1 {os.getpid()} to toggle feed delay.", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == "__main__":
    main()

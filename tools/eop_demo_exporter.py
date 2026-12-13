"""Small deterministic Prometheus exporter for the disposable EOP ITSM demo."""
from __future__ import annotations

import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


STATE = {"service_up": 1, "http_5xx_rate": 0.0, "p95_latency": 0.1, "workflow_backlog": 0}
LOCK = threading.Lock()


SCENARIOS = {
    "normal": {"service_up": 1, "http_5xx_rate": 0.0, "p95_latency": 0.1, "workflow_backlog": 0},
    # Each priority scenario changes only its own signal so the demo produces
    # one intended alert instead of several simultaneous incidents.
    "p1-service-down": {"service_up": 0, "http_5xx_rate": 0.0, "p95_latency": 0.1, "workflow_backlog": 0},
    "p2-http-500": {"service_up": 1, "http_5xx_rate": 0.10, "p95_latency": 0.1, "workflow_backlog": 0},
    "p3-high-latency": {"service_up": 1, "http_5xx_rate": 0.01, "p95_latency": 0.8, "workflow_backlog": 0},
    "p4-workflow-backlog": {"service_up": 1, "http_5xx_rate": 0.01, "p95_latency": 0.1, "workflow_backlog": 60},
    "change-candidate": {"service_up": 1, "http_5xx_rate": 0.0, "p95_latency": 0.1, "workflow_backlog": 100},
}


def metrics() -> bytes:
    with LOCK:
        state = dict(STATE)
    body = "".join(
        [
            "# HELP eop_demo_service_up Synthetic EOP service availability.\n",
            "# TYPE eop_demo_service_up gauge\n",
            f"eop_demo_service_up{{service_name=\"workflow-service\",instance=\"demo\"}} {state['service_up']}\n",
            "# HELP eop_demo_http_5xx_rate Synthetic HTTP 5xx ratio.\n",
            "# TYPE eop_demo_http_5xx_rate gauge\n",
            f"eop_demo_http_5xx_rate{{service_name=\"workflow-service\"}} {state['http_5xx_rate']}\n",
            "# HELP eop_demo_p95_latency_seconds Synthetic p95 latency.\n",
            "# TYPE eop_demo_p95_latency_seconds gauge\n",
            f"eop_demo_p95_latency_seconds{{service_name=\"workflow-service\"}} {state['p95_latency']}\n",
            "# HELP eop_demo_workflow_backlog Pending onboarding tasks.\n",
            "# TYPE eop_demo_workflow_backlog gauge\n",
            f"eop_demo_workflow_backlog{{service_name=\"workflow-service\"}} {state['workflow_backlog']}\n",
        ]
    )
    return body.encode("utf-8")


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_args: object) -> None:
        return

    def send_json(self, status: int, payload: dict[str, object]) -> None:
        encoded = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(encoded)))
        self.end_headers()
        self.wfile.write(encoded)

    def do_GET(self) -> None:  # noqa: N802
        if self.path == "/metrics":
            payload = metrics()
            self.send_response(200)
            self.send_header("Content-Type", "text/plain; version=0.0.4")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
            return
        if self.path == "/health":
            self.send_json(200, {"status": "UP", "service": "eop-demo-exporter"})
            return
        self.send_json(404, {"error": "not found"})

    def do_POST(self) -> None:  # noqa: N802
        if self.path not in {"/scenario", "/reset"}:
            self.send_json(404, {"error": "not found"})
            return
        if self.path == "/reset":
            scenario = "normal"
        else:
            length = int(self.headers.get("Content-Length", "0"))
            body = json.loads(self.rfile.read(length) or b"{}")
            scenario = body.get("scenario", "normal")
        if scenario not in SCENARIOS:
            self.send_json(400, {"error": "unknown scenario", "allowed": sorted(SCENARIOS)})
            return
        with LOCK:
            STATE.update(SCENARIOS[scenario])
        self.send_json(200, {"scenario": scenario, "metrics": STATE})


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", 9109), Handler).serve_forever()

"""Run safe synthetic Prometheus scenarios for the EOP ITSM demo."""
from __future__ import annotations

import argparse
import json
import time
from urllib import request


SCENARIOS = ["normal", "p1-service-down", "p2-http-500", "p3-high-latency", "p4-workflow-backlog", "change-candidate"]


def post(url: str, payload: dict[str, object] | None = None) -> dict[str, object]:
    body = json.dumps(payload or {}).encode("utf-8")
    req = request.Request(url, data=body, headers={"Content-Type": "application/json"}, method="POST")
    with request.urlopen(req, timeout=15) as response:
        return json.loads(response.read().decode("utf-8"))


def main() -> None:
    parser = argparse.ArgumentParser(description="Drive the disposable EOP Prometheus/Alertmanager ITSM demo.")
    parser.add_argument("--scenario", choices=SCENARIOS, required=True)
    parser.add_argument("--exporter-url", default="http://localhost:9109")
    parser.add_argument("--duration", type=int, default=45, help="Seconds to keep the failure active.")
    parser.add_argument("--reset", action="store_true", help="Reset metrics after the scenario.")
    args = parser.parse_args()
    if args.duration < 10 or args.duration > 900:
        raise SystemExit("--duration must be between 10 and 900 seconds")

    result = post(f"{args.exporter_url.rstrip('/')}/scenario", {"scenario": args.scenario})
    print(json.dumps(result, indent=2))
    print(f"Scenario '{args.scenario}' is active for {args.duration}s.")
    print("Observe Prometheus /alerts, Alertmanager, the bridge logs, and ServiceNow during this window.")
    time.sleep(args.duration)
    if args.reset:
        print(json.dumps(post(f"{args.exporter_url.rstrip('/')}/reset"), indent=2))
        print("Metrics reset to normal. Wait for the Prometheus alert to resolve.")


if __name__ == "__main__":
    main()

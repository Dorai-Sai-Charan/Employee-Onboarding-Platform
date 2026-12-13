"""Generate a structured Excalidraw architecture diagram for the EOP platform."""
from __future__ import annotations

import json
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "docs" / "eop-platform-architecture.excalidraw"

BG = "#f8fafc"
INK = "#172033"
MUTED = "#526176"
BLUE = "#dbeafe"
BLUE_STROKE = "#2563eb"
TEAL = "#ccfbf1"
TEAL_STROKE = "#0f766e"
ORANGE = "#ffedd5"
ORANGE_STROKE = "#c2410c"
GREEN = "#dcfce7"
GREEN_STROKE = "#15803d"
PURPLE = "#ede9fe"
PURPLE_STROKE = "#6d28d9"
RED = "#fee2e2"
RED_STROKE = "#b91c1c"
GRAY = "#eef2f7"
GRAY_STROKE = "#64748b"

_elements = []
_counter = 0

def uid(prefix="e"):
    global _counter
    _counter += 1
    return f"{prefix}-{_counter}-{uuid.uuid4().hex[:8]}"

def base(kind, x, y, w, h, stroke, background, group=None):
    return {
        "id": uid(kind), "type": kind, "x": x, "y": y, "width": w, "height": h,
        "angle": 0, "strokeColor": stroke, "backgroundColor": background,
        "fillStyle": "solid", "strokeWidth": 2, "strokeStyle": "solid",
        "roughness": 0, "opacity": 100, "groupIds": [group] if group else [],
        "frameId": None, "index": None, "roundness": {"type": 3} if kind == "rectangle" else None,
        "seed": _counter * 137, "version": 1, "versionNonce": _counter * 997,
        "isDeleted": False, "boundElements": None, "updated": 1,
        "link": None, "locked": False,
    }

def rect(x, y, w, h, stroke=GRAY_STROKE, background=GRAY, group=None):
    e = base("rectangle", x, y, w, h, stroke, background, group)
    _elements.append(e)
    return e["id"]

def text(value, x, y, w, h, size=22, color=INK, bold=False, align="left", group=None):
    e = base("text", x, y, w, h, color, "transparent", group)
    e.update({
        "text": value, "fontSize": size, "fontFamily": 1, "textAlign": align,
        "verticalAlign": "middle", "containerId": None, "originalText": value,
        "autoResize": True, "lineHeight": 1.25, "rawText": value,
        "baseline": int(size * 0.8), "strokeColor": color, "backgroundColor": "transparent",
    })
    e["roundness"] = None
    _elements.append(e)
    return e["id"]

def box(title, body, x, y, w, h, stroke, background, title_size=20, body_size=15):
    group = uid("group")
    rect(x, y, w, h, stroke, background, group)
    text(title, x + 16, y + 12, w - 32, 30, title_size, stroke, True, "left", group)
    text(body, x + 16, y + 50, w - 32, h - 62, body_size, INK, False, "left", group)
    return group

def arrow(x1, y1, x2, y2, label=None, color=MUTED, dashed=False, width=2):
    dx, dy = x2 - x1, y2 - y1
    e = base("arrow", x1, y1, dx, dy, color, "transparent")
    e.update({
        "points": [[0, 0], [dx, dy]], "lastCommittedPoint": None,
        "startBinding": None, "endBinding": None, "startArrowhead": None,
        "endArrowhead": "arrow", "elbowed": False,
    })
    e["strokeStyle"] = "dashed" if dashed else "solid"
    e["strokeWidth"] = width
    e["roundness"] = {"type": 2}
    _elements.append(e)
    if label:
        text(label, min(x1, x2) + abs(dx) * 0.35, min(y1, y2) - 22, max(120, abs(dx) * 0.35), 24, 13, color, False, "center")
    return e["id"]

def section(label, x, y, w, h, color):
    rect(x, y, w, h, color, "transparent")
    text(label, x + 15, y + 10, w - 30, 28, 18, color, True)

def build():
    # Canvas title and legend
    text("Employee Onboarding Platform — End-to-End Architecture", 70, 35, 2260, 48, 32, INK, True, "center")
    text("Business workflow + microservices + eventing + observability + ITIL/ServiceNow control loop", 70, 85, 2260, 30, 17, MUTED, False, "center")

    # Major zones
    section("1  EXPERIENCE & BUSINESS ACTORS", 55, 145, 310, 1030, BLUE_STROKE)
    section("2  PLATFORM EDGE & SERVICE CONTROL", 400, 145, 420, 1030, TEAL_STROKE)
    section("3  EOP DOMAIN SERVICES", 855, 145, 555, 1030, BLUE_STROKE)
    section("4  DATA & EVENT BACKBONE", 1445, 145, 360, 1030, ORANGE_STROKE)
    section("5  OBSERVABILITY → ITSM", 1840, 145, 505, 1030, PURPLE_STROKE)

    # Experience
    box("HR / Admin", "Creates employees\nAssigns managers and tasks\nMonitors onboarding progress", 80, 230, 255, 140, BLUE_STROKE, BLUE)
    box("Manager", "Views direct reports\nApproves onboarding items\nProvides decisions", 80, 410, 255, 140, BLUE_STROKE, BLUE)
    box("New Hire", "Completes profile\nUpdates checklist\nViews access status", 80, 590, 255, 140, BLUE_STROKE, BLUE)
    box("IT Support", "Fulfills access requests\nGrants application/system access\nTracks provisioning", 80, 770, 255, 140, BLUE_STROKE, BLUE)
    box("React Client", "Role-based dashboard\nEmployees, approvals, tasks, access\nVite dev server / Nginx build", 80, 955, 255, 140, TEAL_STROKE, TEAL)

    # Edge/control
    box("API Gateway :9000", "Only public backend entry point\nJWT validation\nRate limiting + circuit breakers\nRoutes REST APIs", 440, 230, 335, 165, TEAL_STROKE, TEAL)
    box("Eureka :8761", "Service discovery registry\nAuth, Employee, Workflow, Audit\nGateway discovers service instances", 440, 455, 335, 135, GREEN_STROKE, GREEN)
    box("Config Server :8888", "Centralized YAML configuration\nService-specific fallbacks\nEnvironment-aware settings", 440, 645, 335, 135, GREEN_STROKE, GREEN)
    box("Kubernetes / Kind", "Namespace: eop\nIndependent deployments and services\nHealth probes and rollout checks", 440, 835, 335, 180, GRAY_STROKE, GRAY)

    # Domain services
    box("auth-service :8081", "Owns users + sessions\nLogin, JWT, refresh, roles\nManager validation / user provisioning", 890, 220, 235, 155, BLUE_STROKE, BLUE)
    box("employee-service :8082", "Owns employees\nProfile, hierarchy, status\nConsumes completion events", 1165, 220, 235, 155, BLUE_STROKE, BLUE)
    box("workflow-service :8083", "Owns tasks, approvals, access requests\nDashboard calculations\nPublishes completion events", 890, 455, 235, 180, TEAL_STROKE, TEAL)
    box("audit-service :5001", "Node.js dispatch service\nConsumes events\nMongoDB audit logs + notifications\nNodemailer delivery", 1165, 455, 235, 180, TEAL_STROKE, TEAL)
    box("Resilience boundaries", "Feign calls between services\nTimeouts, retry, circuit breaker\nBulkhead and fallback behavior", 890, 735, 510, 125, GREEN_STROKE, GREEN)
    box("Business outcomes", "Employee created → credentials\nTasks/approvals/access progress\nAudit trail and reminders", 890, 930, 510, 130, ORANGE_STROKE, ORANGE)

    # Data/event backbone
    box("MySQL / eop_core", "Relational source of truth\nusers, sessions, employees\ntasks, approval_items, access_requests", 1490, 220, 270, 175, ORANGE_STROKE, ORANGE)
    box("Kafka :9092", "Asynchronous event backbone\neop-events\nemployee-completion-events", 1490, 485, 270, 145, ORANGE_STROKE, ORANGE)
    box("MongoDB / eop_audit", "Append-only documents\naudit_logs\nnotifications", 1490, 720, 270, 145, ORANGE_STROKE, ORANGE)
    box("Core data rule", "Java services own business data.\nNode owns audit/notification dispatch.\nCross-service reads use Feign, not cross-service JPA.", 1490, 955, 270, 140, RED_STROKE, RED)

    # Observability / ITSM
    box("OpenTelemetry Collector", "OTLP metrics, traces, logs\nfilelog for container logs\nresource + batch processing", 1885, 220, 215, 155, PURPLE_STROKE, PURPLE)
    box("Prometheus", "Scrapes Collector metrics\nSLIs, SLOs, error budgets\nEOP alert rules", 2125, 220, 180, 155, PURPLE_STROKE, PURPLE)
    box("Grafana", "Operational dashboards\nMetrics + logs + traces\nSLO/error-budget views", 1885, 475, 215, 135, PURPLE_STROKE, PURPLE)
    box("Jaeger / Loki / Kibana", "Jaeger: distributed traces\nLoki: operational logs\nKibana: full-text investigation", 2125, 475, 180, 160, PURPLE_STROKE, PURPLE)
    box("Alertmanager", "Groups and routes alerts\nRepeat/resolved notifications\nWebhook handoff", 1885, 730, 215, 145, ORANGE_STROKE, ORANGE)
    box("EOP ITSM Bridge", "Validates payload\nFingerprint deduplication\nMaps service → CI → group\nREST calls to ServiceNow", 2125, 730, 180, 180, GREEN_STROKE, GREEN)
    box("ServiceNow Zurich", "incident → problem → known error → change_request\nP1–P4 SLAs\nCMDB/CIs, groups, catalog, reports\nCustom: onboarding/access/alert-event", 1885, 985, 420, 145, BLUE_STROKE, BLUE)

    # Main arrows
    arrow(335, 1025, 440, 310, "REST", BLUE_STROKE)
    arrow(775, 310, 890, 295, "routes", TEAL_STROKE)
    arrow(775, 310, 890, 530, "routes", TEAL_STROKE)
    arrow(775, 310, 1165, 530, "audit route", TEAL_STROKE)
    arrow(775, 520, 890, 295, "discovery", GREEN_STROKE, True)
    arrow(775, 710, 890, 295, "config", GREEN_STROKE, True)
    arrow(1125, 298, 1165, 298, "Feign", BLUE_STROKE, True)
    arrow(1125, 540, 1165, 540, "events", TEAL_STROKE)
    arrow(1165, 375, 1490, 300, "MySQL", ORANGE_STROKE)
    arrow(890, 540, 1490, 550, "publish", ORANGE_STROKE)
    arrow(1165, 540, 1490, 550, "consume", ORANGE_STROKE)
    arrow(1400, 540, 1490, 790, "eop-events", ORANGE_STROKE)
    arrow(1760, 550, 1885, 550, "telemetry", PURPLE_STROKE)
    arrow(1400, 1000, 1885, 300, "metrics / traces / logs", PURPLE_STROKE, True)
    arrow(2100, 298, 2125, 298, "scrape", PURPLE_STROKE)
    arrow(2215, 375, 1990, 475, "metrics", PURPLE_STROKE, True)
    arrow(2100, 805, 2125, 805, "webhook", ORANGE_STROKE)
    arrow(2215, 910, 2095, 985, "REST API", GREEN_STROKE)

    # ITIL lifecycle callout across bottom
    section("ITIL CONTROL LOOP — what the alert means in the EOP domain", 55, 1215, 2290, 155, BLUE_STROKE)
    labels = [
        ("Failure signal", "service down / 5xx / latency / backlog"),
        ("Incident", "restore service; P1–P4 + SLA"),
        ("Problem", "recurrence threshold + RCA"),
        ("Known Error", "confirmed cause + workaround"),
        ("Change", "standard/normal remediation"),
        ("Recovery", "alert resolves; validate SLO"),
    ]
    x = 80
    for i, (head, body) in enumerate(labels):
        w = 340
        color = [ORANGE_STROKE, BLUE_STROKE, TEAL_STROKE, GREEN_STROKE, ORANGE_STROKE, PURPLE_STROKE][i]
        back = [ORANGE, BLUE, TEAL, GREEN, ORANGE, PURPLE][i]
        box(head, body, x, 1270, w, 75, color, back, 16, 12)
        if i < len(labels) - 1:
            arrow(x + w, 1307, x + w + 35, 1307, color=color)
        x += 385

    # Legend
    text("Solid arrows = runtime/data flow   •   Dashed arrows = control/discovery/telemetry relationship   •   Colors separate business, platform, data, observability, and ITSM concerns", 85, 1385, 2200, 28, 14, MUTED, False, "center")

    payload = {
        "type": "excalidraw",
        "version": 2,
        "source": "https://excalidraw.com",
        "elements": _elements,
        "appState": {
            "gridSize": None,
            "viewBackgroundColor": BG,
            "scrollX": 0,
            "scrollY": 0,
            "zoom": {"value": 0.62},
            "theme": "light",
            "currentItemStrokeColor": INK,
            "currentItemBackgroundColor": "transparent",
            "currentItemFillStyle": "solid",
            "currentItemStrokeWidth": 2,
            "currentItemStrokeStyle": "solid",
            "currentItemRoughness": 0,
            "currentItemOpacity": 100,
            "currentItemFontFamily": 1,
            "currentItemFontSize": 20,
            "currentItemTextAlign": "left",
            "currentItemStartArrowhead": None,
            "currentItemEndArrowhead": "arrow",
            "currentItemArrowhead": "arrow",
            "currentItemRoundness": {"type": 3},
            "showWelcomeScreen": False,
            "showGrid": False,
        },
        "files": {},
    }
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps(payload, indent=2), encoding="utf-8")
    print(f"Generated {OUTPUT} with {len(_elements)} elements")

if __name__ == "__main__":
    build()

"""Prometheus Alertmanager to ServiceNow bridge for the EOP capstone."""
from __future__ import annotations

import hashlib
import json
import logging
import os
from dataclasses import dataclass
from typing import Any
from urllib.parse import quote, urlsplit, urlunsplit

import requests
from flask import Flask, jsonify, request

LOGGER = logging.getLogger("eop-itsm-bridge")
logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"))
app = Flask(__name__)


@dataclass(frozen=True)
class Settings:
    instance_url: str
    username: str
    password: str
    enabled: bool
    dry_run: bool
    recurrence_threshold: int
    timeout_seconds: int


def normalize_instance(value: str) -> str:
    parsed = urlsplit(value.strip())
    if parsed.scheme not in {"http", "https"} or not parsed.netloc:
        raise ValueError("SERVICENOW_INSTANCE_URL must be an absolute HTTP(S) URL")
    return urlunsplit((parsed.scheme, parsed.netloc, "", "", "")).rstrip("/")


def settings_from_env() -> Settings:
    return Settings(
        instance_url=normalize_instance(os.environ["SERVICENOW_INSTANCE_URL"]),
        username=os.environ["SERVICENOW_USERNAME"],
        password=os.environ["SERVICENOW_PASSWORD"],
        enabled=os.getenv("SERVICENOW_ENABLED", "true").lower() == "true",
        dry_run=os.getenv("DRY_RUN", "false").lower() == "true",
        recurrence_threshold=int(os.getenv("ITSM_PROBLEM_RECURRENCE_THRESHOLD", "3")),
        timeout_seconds=int(os.getenv("SERVICENOW_TIMEOUT_SECONDS", "20")),
    )


SETTINGS = settings_from_env()


class ServiceNowClient:
    def __init__(self, settings: Settings) -> None:
        self.settings = settings
        self.session = requests.Session()
        self.session.auth = (settings.username, settings.password)
        self.session.headers.update({"Accept": "application/json", "Content-Type": "application/json"})

    def request(self, method: str, table: str, suffix: str = "", payload: dict[str, Any] | None = None) -> dict[str, Any]:
        if not self.settings.enabled or self.settings.dry_run:
            return {"result": {"sys_id": "dry-run", "number": "DRY-RUN"}}
        response = self.session.request(
            method,
            f"{self.settings.instance_url}/api/now/table/{table}{suffix}",
            json=payload,
            timeout=self.settings.timeout_seconds,
        )
        response.raise_for_status()
        return response.json()

    def query(self, table: str, encoded_query: str, fields: str = "sys_id,number") -> list[dict[str, Any]]:
        query = quote(encoded_query, safe="=^@.,|<>")
        data = self.request("GET", table, f"?sysparm_query={query}&sysparm_fields={fields}&sysparm_limit=20")
        return data.get("result", [])

    def create(self, table: str, payload: dict[str, Any]) -> dict[str, Any]:
        return self.request("POST", table, payload=payload).get("result", {})

    def update(self, table: str, sys_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        return self.request("PATCH", table, f"/{sys_id}", payload).get("result", {})

    def group_id(self, name: str) -> str:
        rows = self.query("sys_user_group", f"name={name}", "sys_id,name")
        return rows[0]["sys_id"] if rows else ""

    def user_id(self, username: str) -> str:
        rows = self.query("sys_user", f"user_name={username}", "sys_id,user_name")
        return rows[0]["sys_id"] if rows else ""

    def ci_id(self, name: str) -> str:
        rows = self.query("cmdb_ci", f"name={name}", "sys_id,name")
        return rows[0]["sys_id"] if rows else ""

    def service_id(self, name: str) -> str:
        rows = self.query("cmdb_ci_service", f"name={name}", "sys_id,name")
        return rows[0]["sys_id"] if rows else ""


SNOW = ServiceNowClient(SETTINGS)

GROUP_BY_SERVICE = {
    "api-gateway": "EOP Platform Engineering",
    "auth-service": "EOP Application Support",
    "employee-service": "EOP Application Support",
    "workflow-service": "EOP Application Support",
    "audit-service": "EOP Application Support",
    "kafka": "EOP Data and Messaging",
    "mysql": "EOP Data and Messaging",
    "mongodb": "EOP Data and Messaging",
}
CI_BY_SERVICE = {
    "api-gateway": "EOP API Gateway",
    "auth-service": "EOP Auth Service",
    "employee-service": "EOP Employee Service",
    "workflow-service": "EOP Workflow Service",
    "audit-service": "EOP Audit Service",
    "kafka": "EOP Kafka",
    "mysql": "EOP MySQL",
    "mongodb": "EOP MongoDB",
}
SERVICE_BY_SERVICE = {
    "workflow-service": "Onboarding Workflow Service",
    "employee-service": "Employee Onboarding Platform",
    "auth-service": "Employee Onboarding Platform",
    "audit-service": "Employee Onboarding Platform",
    "api-gateway": "Employee Onboarding Platform",
}


def stable_alert_key(alert: dict[str, Any]) -> str:
    labels = alert.get("labels", {})
    fingerprint = alert.get("fingerprint")
    source = fingerprint or json.dumps(sorted(labels.items()), separators=(",", ":"))
    return hashlib.sha256(source.encode("utf-8")).hexdigest()[:40]


def normalize_alert(raw: dict[str, Any]) -> dict[str, Any]:
    labels = raw.get("labels", {})
    annotations = raw.get("annotations", {})
    service = labels.get("service_name", labels.get("service", labels.get("exported_job", labels.get("job", "unknown"))))
    return {
        "key": stable_alert_key(raw),
        "fingerprint": raw.get("fingerprint", ""),
        "status": raw.get("status", "firing"),
        "alert_name": labels.get("alertname", "UnknownAlert"),
        "severity": labels.get("severity", "warning"),
        "priority": labels.get("itsm_priority", ""),
        "service": service,
        "instance": labels.get("instance", "unknown"),
        "summary": annotations.get("summary", labels.get("alertname", "EOP monitoring alert")),
        "description": annotations.get("description", ""),
        "starts_at": raw.get("startsAt", ""),
        "ends_at": raw.get("endsAt", ""),
        "runbook": annotations.get("runbook_url", annotations.get("runbook", "")),
        "create_change": labels.get("itsm_change", "false").lower() == "true",
        "change_type": labels.get("change_type", "normal").lower(),
    }


def impact_urgency(alert: dict[str, Any]) -> tuple[str, str]:
    explicit = alert["priority"]
    if explicit in {"1", "2", "3", "4"}:
        return {"1": ("1", "1"), "2": ("1", "2"), "3": ("2", "2"), "4": ("3", "3")}[explicit]
    return {"critical": ("1", "1"), "warning": ("2", "2"), "info": ("3", "3")}.get(alert["severity"], ("3", "3"))


def event_rows(alert: dict[str, Any]) -> list[dict[str, Any]]:
    return SNOW.query(
        "u_eop_alert_event",
        f"u_alert_key={alert['key']}",
        "sys_id,u_alert_key,u_incident_number,u_problem_number,u_recurrence_count,u_status",
    )


def incident_payload(alert: dict[str, Any]) -> dict[str, Any]:
    impact, urgency = impact_urgency(alert)
    group_id = SNOW.group_id(GROUP_BY_SERVICE.get(alert["service"], "EOP Platform Engineering"))
    ci_id = SNOW.ci_id(CI_BY_SERVICE.get(alert["service"], "EOP Workflow Service"))
    business_service_id = SNOW.service_id(SERVICE_BY_SERVICE.get(alert["service"], "Employee Onboarding Platform"))
    caller_id = SNOW.user_id("eop.service.desk")
    payload: dict[str, Any] = {
        "short_description": f"[AUTO] {alert['summary']}"[:160],
        "description": (
            f"Alert: {alert['alert_name']}\nService: {alert['service']}\n"
            f"Instance: {alert['instance']}\nSeverity: {alert['severity']}\n"
            f"Starts: {alert['starts_at']}\nDescription: {alert['description']}\n"
            f"Runbook: {alert['runbook']}"
        ),
        "impact": impact,
        "urgency": urgency,
        "category": "software",
        "assignment_group": group_id,
        "cmdb_ci": ci_id,
        "business_service": business_service_id,
        "caller_id": caller_id,
        "contact_type": "monitoring",
        "work_notes": f"Created from Alertmanager fingerprint {alert['fingerprint'] or alert['key']}.",
    }
    return {key: value for key, value in payload.items() if value}


def create_or_update_problem(alert: dict[str, Any], event: dict[str, Any], incident_number: str) -> dict[str, str]:
    recurrence = int(event.get("u_recurrence_count") or 0)
    if recurrence < SETTINGS.recurrence_threshold:
        return {"number": event.get("u_problem_number", ""), "sys_id": ""}
    if event.get("u_problem_number"):
        rows = SNOW.query("problem", f"number={event['u_problem_number']}", "sys_id,number")
        return rows[0] if rows else {"number": event["u_problem_number"], "sys_id": ""}
    title = f"EOP recurring alert: {alert['alert_name']}"
    existing = SNOW.query("problem", f"short_description={title}", "sys_id,number")
    if existing:
        problem = existing[0]
    else:
        group_id = SNOW.group_id("EOP Problem Management")
        problem = SNOW.create("problem", {
            "short_description": title,
            "description": f"Recurring {alert['service']} monitoring alert. Related incident: {incident_number}.",
            "cause_notes": "Investigate the confirmed technical root cause and contributing factors.",
            "workaround": "Apply the service runbook and reduce or isolate the synthetic load.",
            "known_error": True,
            "assignment_group": group_id,
            "impact": impact_urgency(alert)[0],
            "urgency": impact_urgency(alert)[1],
        })
    if incident_number and problem.get("sys_id"):
        rows = SNOW.query("incident", f"number={incident_number}", "sys_id,number")
        if rows:
            SNOW.update("incident", rows[0]["sys_id"], {"problem_id": problem["sys_id"]})
    return problem


def create_or_update_change(alert: dict[str, Any], problem: dict[str, str], incident_number: str) -> str | None:
    if not problem.get("number") or not alert["create_change"] or alert["change_type"] not in {"standard", "normal"}:
        return None
    title = f"EOP remediation: {alert['alert_name']}"
    existing = SNOW.query("change_request", f"short_description={title}", "sys_id,number")
    if existing:
        return existing[0].get("number")
    group_name = "EOP Platform Engineering" if alert["change_type"] == "standard" else "EOP CAB"
    payload = {
        "short_description": title,
        "type": alert["change_type"],
        "assignment_group": SNOW.group_id(group_name),
        "description": f"Permanent remediation for Problem {problem['number']} and Incident {incident_number}.",
        "justification": "Prevent recurrence of an actionable EOP monitoring failure.",
        "implementation_plan": "Apply the approved remediation, monitor the affected CI, and verify the SLO.",
        "test_plan": "Confirm alert resolution, service health, latency, errors, and workflow recovery.",
        "backout_plan": "Revert the deployment or configuration and verify service recovery.",
        "risk_impact_analysis": "Review impact before implementation; standard changes require an approved model.",
        "parent": problem.get("sys_id", ""),
    }
    return SNOW.create("change_request", {key: value for key, value in payload.items() if value}).get("number")


def process_firing(alert: dict[str, Any]) -> dict[str, Any]:
    rows = event_rows(alert)
    event = rows[0] if rows else {}
    recurrence = int(event.get("u_recurrence_count") or 0) + 1
    incident_number = event.get("u_incident_number", "")
    if incident_number:
        incidents = SNOW.query("incident", f"number={incident_number}", "sys_id,number")
        if incidents:
            SNOW.update("incident", incidents[0]["sys_id"], {"work_notes": f"Repeated Alertmanager event {recurrence}: {alert['description']}"})
    else:
        incident_number = SNOW.create("incident", incident_payload(alert)).get("number", "")
    event_payload = {
        "u_alert_key": alert["key"], "u_alert_name": alert["alert_name"], "u_status": "firing",
        "u_severity": alert["severity"], "u_service_name": alert["service"], "u_instance": alert["instance"],
        "u_fingerprint": alert["fingerprint"], "u_starts_at": alert["starts_at"], "u_incident_number": incident_number,
        "u_recurrence_count": recurrence, "u_processed": True,
        "u_payload_json": json.dumps({"alert_name": alert["alert_name"], "service": alert["service"], "severity": alert["severity"]}),
    }
    if event.get("sys_id"):
        SNOW.update("u_eop_alert_event", event["sys_id"], event_payload)
        event.update(event_payload)
    else:
        event = SNOW.create("u_eop_alert_event", event_payload)
    problem = create_or_update_problem(alert, event, incident_number)
    change = create_or_update_change(alert, problem, incident_number)
    if problem.get("number") and event.get("sys_id"):
        SNOW.update("u_eop_alert_event", event["sys_id"], {"u_problem_number": problem["number"]})
    return {"incident": incident_number, "problem": problem.get("number"), "change": change, "recurrence": recurrence}


def process_resolved(alert: dict[str, Any]) -> dict[str, Any]:
    rows = event_rows(alert)
    if not rows or not rows[0].get("u_incident_number"):
        return {"status": "resolved", "incident": None}
    event = rows[0]
    incidents = SNOW.query("incident", f"number={event['u_incident_number']}", "sys_id,number")
    if incidents:
        SNOW.update("incident", incidents[0]["sys_id"], {
            "state": "6", "close_code": "Solved (Permanently)",
            "close_notes": "Monitoring alert recovered; validate the related SLO and Problem before closure.",
            "work_notes": f"Alert resolved at {alert['ends_at'] or 'unknown'}.",
        })
    if event.get("sys_id"):
        SNOW.update("u_eop_alert_event", event["sys_id"], {"u_status": "resolved", "u_ends_at": alert["ends_at"]})
    return {"status": "resolved", "incident": event["u_incident_number"]}


@app.get("/health")
def health() -> Any:
    return jsonify({"status": "UP", "service": "eop-itsm-bridge", "dry_run": SETTINGS.dry_run})


@app.post("/webhook")
def webhook() -> Any:
    data = request.get_json(silent=True) or {}
    results = []
    try:
        for raw_alert in data.get("alerts", []):
            alert = normalize_alert(raw_alert)
            results.append(process_firing(alert) if alert["status"] == "firing" else process_resolved(alert))
        return jsonify({"status": "processed", "results": results})
    except requests.RequestException as exc:
        LOGGER.exception("ServiceNow request failed")
        return jsonify({"error": "ServiceNow request failed", "detail": str(exc)}), 502
    except (KeyError, ValueError, TypeError) as exc:
        LOGGER.exception("Invalid alert or configuration")
        return jsonify({"error": "Invalid alert/configuration", "detail": str(exc)}), 400


@app.post("/test-alert")
def test_alert() -> Any:
    body = request.get_json(silent=True) or {}
    raw = {
        "status": "firing", "fingerprint": body.get("fingerprint", "eop-manual-demo"),
        "labels": {
            "alertname": body.get("alertname", "EOPDemoServiceDown"),
            "severity": body.get("severity", "critical"),
            "itsm_priority": str(body.get("priority", "1")),
            "service_name": body.get("service_name", "workflow-service"),
            "itsm_change": str(body.get("itsm_change", "false")).lower(),
            "change_type": body.get("change_type", "normal"),
        },
        "annotations": {
            "summary": body.get("summary", "EOP controlled demo failure"),
            "description": body.get("description", "Synthetic failure for ITSM demonstration."),
        },
    }
    try:
        return jsonify(process_firing(normalize_alert(raw)))
    except requests.RequestException as exc:
        LOGGER.exception("ServiceNow request failed")
        return jsonify({"error": "ServiceNow request failed", "detail": str(exc)}), 502


if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.getenv("PORT", "5005")))

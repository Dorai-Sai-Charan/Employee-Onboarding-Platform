"""Generate the EOP ITIL/ServiceNow capstone presentation."""
from __future__ import annotations

from pathlib import Path
from typing import Iterable

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_AUTO_SHAPE_TYPE, MSO_CONNECTOR
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt

ROOT = Path(__file__).resolve().parents[1]
SCREENSHOTS = ROOT / "servicenow" / "screenshots"
OUTPUT = ROOT / "capstone-project-eop-itsm-updated.pptx"

NAVY = RGBColor(11, 24, 43)
BLUE = RGBColor(30, 115, 190)
TEAL = RGBColor(0, 153, 153)
ORANGE = RGBColor(235, 137, 44)
GREEN = RGBColor(40, 160, 100)
WHITE = RGBColor(248, 250, 252)
MUTED = RGBColor(181, 195, 214)
DARK = RGBColor(29, 43, 62)

W = Inches(13.333)
H = Inches(7.5)


def img(name: str) -> Path:
    return SCREENSHOTS / name


def add_background(slide: object, color: RGBColor = NAVY) -> None:
    shape = slide.shapes.add_shape(MSO_AUTO_SHAPE_TYPE.RECTANGLE, 0, 0, W, H)
    shape.fill.solid()
    shape.fill.fore_color.rgb = color
    shape.line.fill.background()
    slide.shapes._spTree.remove(shape._element)
    slide.shapes._spTree.insert(2, shape._element)


def add_text(slide: object, text: str, x: float, y: float, w: float, h: float,
             size: int = 18, color: RGBColor = WHITE, bold: bool = False,
             align: PP_ALIGN = PP_ALIGN.LEFT, font: str = "Aptos") -> object:
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.margin_left = Pt(4)
    tf.margin_right = Pt(4)
    tf.margin_top = Pt(3)
    tf.margin_bottom = Pt(3)
    p = tf.paragraphs[0]
    p.alignment = align
    run = p.add_run()
    run.text = text
    run.font.name = font
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.color.rgb = color
    return box


def add_rich_lines(slide: object, lines: Iterable[tuple[str, int, RGBColor, bool]],
                   x: float, y: float, w: float, h: float, spacing: int = 4) -> object:
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.margin_left = Pt(5)
    tf.margin_right = Pt(5)
    for idx, (text, size, color, bold) in enumerate(lines):
        p = tf.paragraphs[0] if idx == 0 else tf.add_paragraph()
        p.space_after = Pt(spacing)
        run = p.add_run()
        run.text = text
        run.font.name = "Aptos"
        run.font.size = Pt(size)
        run.font.bold = bold
        run.font.color.rgb = color
    return box


def add_header(slide: object, title: str, subtitle: str = "") -> None:
    add_text(slide, title, 0.55, 0.26, 12.1, 0.45, 25, WHITE, True)
    if subtitle:
        add_text(slide, subtitle, 0.58, 0.78, 12.0, 0.35, 11, MUTED)
    line = slide.shapes.add_shape(MSO_AUTO_SHAPE_TYPE.RECTANGLE, Inches(0.58), Inches(1.13), Inches(12.15), Inches(0.025))
    line.fill.solid()
    line.fill.fore_color.rgb = TEAL
    line.line.fill.background()


def add_footer(slide: object, page: int) -> None:
    add_text(slide, "Employee Onboarding Platform • ITIL 4 / ServiceNow Zurich", 0.58, 7.16, 9.7, 0.18, 8, MUTED)
    add_text(slide, str(page), 12.25, 7.12, 0.45, 0.22, 9, MUTED, False, PP_ALIGN.RIGHT)


def add_panel(slide: object, x: float, y: float, w: float, h: float,
              title: str, body: str, accent: RGBColor = BLUE, body_size: int = 14) -> None:
    panel = slide.shapes.add_shape(MSO_AUTO_SHAPE_TYPE.ROUNDED_RECTANGLE, Inches(x), Inches(y), Inches(w), Inches(h))
    panel.fill.solid()
    panel.fill.fore_color.rgb = DARK
    panel.line.color.rgb = accent
    panel.line.width = Pt(1.4)
    add_text(slide, title, x + 0.14, y + 0.12, w - 0.28, 0.35, 15, accent, True)
    add_text(slide, body, x + 0.14, y + 0.57, w - 0.28, h - 0.7, body_size, WHITE)


def add_image_fit(slide: object, image: Path, x: float, y: float, w: float, h: float,
                  caption: str = "") -> None:
    if not image.exists():
        add_panel(slide, x, y, w, h, "Missing evidence", str(image), ORANGE, 11)
        return
    with Image.open(image) as opened:
        iw, ih = opened.size
    box_ratio = w / h
    image_ratio = iw / ih
    if image_ratio > box_ratio:
        draw_w = w
        draw_h = w / image_ratio
        draw_x = x
        draw_y = y + (h - draw_h) / 2
    else:
        draw_h = h
        draw_w = h * image_ratio
        draw_x = x + (w - draw_w) / 2
        draw_y = y
    slide.shapes.add_picture(str(image), Inches(draw_x), Inches(draw_y), Inches(draw_w), Inches(draw_h))
    if caption:
        add_text(slide, caption, x, y + h + 0.04, w, 0.25, 9, MUTED, False, PP_ALIGN.CENTER)


def add_flow(slide: object, labels: list[str], y: float, colors: list[RGBColor]) -> None:
    left = 0.45
    gap = 0.12
    box_w = (12.35 - gap * (len(labels) - 1)) / len(labels)
    for i, label in enumerate(labels):
        x = left + i * (box_w + gap)
        shape = slide.shapes.add_shape(MSO_AUTO_SHAPE_TYPE.ROUNDED_RECTANGLE, Inches(x), Inches(y), Inches(box_w), Inches(0.75))
        shape.fill.solid()
        shape.fill.fore_color.rgb = colors[i % len(colors)]
        shape.line.color.rgb = WHITE
        add_text(slide, label, x + 0.03, y + 0.12, box_w - 0.06, 0.48, 12, WHITE, True, PP_ALIGN.CENTER)
        if i < len(labels) - 1:
            arrow = slide.shapes.add_connector(MSO_CONNECTOR.STRAIGHT, Inches(x + box_w), Inches(y + 0.37), Inches(x + box_w + gap), Inches(y + 0.37))
            arrow.line.color.rgb = MUTED
            arrow.line.width = Pt(2)
            arrow.line.end_arrowhead = True


def new_slide(prs: Presentation, title: str, subtitle: str = "") -> object:
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_background(slide)
    add_header(slide, title, subtitle)
    add_footer(slide, len(prs.slides))
    return slide


def build() -> None:
    prs = Presentation()
    prs.slide_width = W
    prs.slide_height = H

    # 1. Title
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_background(slide)
    add_text(slide, "Employee Onboarding Platform", 0.75, 1.35, 11.9, 0.8, 36, WHITE, True, PP_ALIGN.CENTER)
    add_text(slide, "ITIL 4 / ServiceNow Zurich Capstone", 0.75, 2.22, 11.9, 0.5, 22, TEAL, True, PP_ALIGN.CENTER)
    add_text(slide, "From SRE observability to governed Incident, Problem, Known Error, and Change Management", 1.25, 3.1, 10.9, 0.5, 16, MUTED, False, PP_ALIGN.CENTER)
    add_flow(slide, ["Observe", "Alert", "Incident", "Problem", "Change", "Recover"], 4.55, [BLUE, ORANGE, TEAL, GREEN, BLUE, TEAL])
    add_text(slide, "Capstone implementation walkthrough", 0.75, 6.35, 11.9, 0.35, 13, MUTED, False, PP_ALIGN.CENTER)

    # 2. Executive summary
    slide = new_slide(prs, "1. Executive Summary", "What was implemented and why")
    add_panel(slide, 0.65, 1.55, 3.85, 4.8, "Business problem", "Replace email/spreadsheet follow-up with a traceable onboarding platform for HR, managers, new hires, and IT.\n\nThe ITSM layer adds controlled ownership, SLA measurement, RCA, approvals, and evidence.", BLUE, 15)
    add_panel(slide, 4.75, 1.55, 3.85, 4.8, "Application domain", "• Employee creation and profile completion\n• Onboarding tasks\n• Manager approvals\n• IT access provisioning\n• Audit and reminders\n• Kafka event delivery\n• API and workflow services", TEAL, 15)
    add_panel(slide, 8.85, 1.55, 3.85, 4.8, "ITIL outcome", "• Incident restores service\n• Problem prevents recurrence\n• Known Error documents cause/workaround\n• Change governs permanent remediation\n• Service Catalog standardizes requests\n• SLAs connect SLOs to support commitments", ORANGE, 15)

    # 3. Architecture
    slide = new_slide(prs, "2. EOP Architecture and Observability", "The application and operational signals used by ITSM")
    add_flow(slide, ["Client", "API Gateway", "Auth / Employee / Workflow", "Kafka + Data Stores", "Audit Service"], 1.55, [BLUE, TEAL, BLUE, ORANGE, GREEN])
    add_panel(slide, 0.75, 3.0, 3.7, 2.25, "Business data", "MySQL owns users, employees, tasks, approvals, and access requests. MongoDB stores audit and notification data.", BLUE, 14)
    add_panel(slide, 4.82, 3.0, 3.7, 2.25, "Event and telemetry", "Kafka carries audit/completion events. OpenTelemetry exports metrics, traces, and logs to the observability stack.", TEAL, 14)
    add_panel(slide, 8.9, 3.0, 3.7, 2.25, "Operational view", "Prometheus evaluates SLO and failure rules. Grafana shows technical health. Alertmanager routes actionable alerts to ServiceNow.", ORANGE, 14)
    add_text(slide, "Key project services: api-gateway • auth-service • employee-service • workflow-service • audit-service", 1.0, 6.0, 11.3, 0.4, 14, MUTED, False, PP_ALIGN.CENTER)

    # 4. ITIL model
    slide = new_slide(prs, "3. ITIL Operating Model", "Each record has a distinct purpose")
    add_flow(slide, ["Alert", "Incident", "Problem", "Known Error", "Change", "Validation"], 1.55, [ORANGE, BLUE, TEAL, GREEN, BLUE, TEAL])
    add_panel(slide, 0.75, 3.0, 2.85, 2.75, "Incident", "Current disruption.\n\nGoal: restore normal service quickly.\n\nRecords priority, CI, assignment, SLA, mitigation, and recovery.", BLUE, 14)
    add_panel(slide, 3.8, 3.0, 2.85, 2.75, "Problem", "Underlying or suspected cause.\n\nLinks recurring Incidents, RCA, owner, workaround, and permanent fix.", TEAL, 14)
    add_panel(slide, 6.85, 3.0, 2.85, 2.75, "Known Error", "Problem with confirmed cause and documented workaround.\n\nUses the Problem known_error field.", GREEN, 14)
    add_panel(slide, 9.9, 3.0, 2.85, 2.75, "Change", "Controlled remediation.\n\nStandard is pre-approved; Normal requires assessment/CAB; Emergency is authorized separately.", ORANGE, 14)

    # 5. Update set/foundation screenshots
    slide = new_slide(prs, "4. ServiceNow Foundation", "Configuration is captured in the EOP ITSM Capstone Update Set")
    add_image_fit(slide, img("Updated Set.png"), 0.65, 1.45, 5.9, 4.7, "Update Set evidence")
    add_image_fit(slide, img("Users.png"), 6.78, 1.45, 5.9, 4.7, "Demo users and role ownership")
    add_text(slide, "Purpose: make every subsequent configuration record portable, auditable, and reviewable.", 1.0, 6.45, 11.3, 0.35, 14, MUTED, False, PP_ALIGN.CENTER)

    # 6 groups roles
    slide = new_slide(prs, "5. Users, Groups, and Roles", "Ownership is separated by operational responsibility")
    add_image_fit(slide, img("Groups.png"), 0.65, 1.45, 5.9, 4.8, "EOP resolver and approval groups")
    add_panel(slide, 6.8, 1.55, 5.75, 4.6, "Role tagging", "Service Desk → itil\nPlatform Engineer → itil\nProblem Manager → problem_admin\nChange Manager → change_manager\n\nThe integration user should be least-privileged. Demo passwords are set manually and never stored in scripts or screenshots.", TEAL, 16)

    # 7 CMDB services
    slide = new_slide(prs, "6. Services and Configuration Items", "Alerts and ITSM records resolve to business and technical ownership")
    add_image_fit(slide, img("services.png"), 0.55, 1.38, 5.95, 4.95, "EOP business services")
    add_image_fit(slide, img("CIs.png"), 6.75, 1.38, 5.95, 4.95, "EOP configuration items")
    add_text(slide, "Example mapping: EOPDemoWorkflowBacklog → Onboarding Workflow Service → EOP Workflow Service → EOP Application Support", 0.75, 6.47, 11.8, 0.35, 12, MUTED, False, PP_ALIGN.CENTER)

    # 8 tables
    slide = new_slide(prs, "7. Domain Custom Tables", "Only domain-specific data is extended; standard ITSM tables remain standard")
    add_image_fit(slide, img("custom tables.png"), 0.65, 1.45, 5.9, 4.9, "Custom table definitions")
    add_panel(slide, 6.8, 1.5, 5.8, 4.8, "EOP tables", "u_eop_onboarding_case\nTracks employee onboarding milestones, status, manager, completion, and related request/Incident.\n\nu_eop_access_provisioning\nTracks application, role, environment, approval, fulfillment, and related request/Incident.\n\nu_eop_alert_event\nStores Alertmanager fingerprint, Incident, Problem, status, and recurrence evidence.", BLUE, 14)

    # 9 SLAs
    slide = new_slide(prs, "8. SLAs and SLO Alignment", "Support commitments are derived from SRE targets")
    add_image_fit(slide, img("SLAs.png"), 0.65, 1.45, 5.9, 4.9, "Configured SLA definitions")
    add_panel(slide, 6.8, 1.5, 5.8, 4.8, "Operational rules", "P1/P2 use 24×7 coverage.\nP3/P4 use business hours.\n\nStart: active Incident with matching priority.\nPause: approved On Hold state.\nStop: Resolved or Closed.\n\nSLO examples:\n• API availability 99%\n• p95 latency < 500ms\n• Event processing within 60 seconds", TEAL, 14)

    # 10 catalog
    slide = new_slide(prs, "9. Service Catalog", "Requests are separated from Incidents")
    add_image_fit(slide, img("service offerings.png"), 0.65, 1.45, 5.9, 4.75, "EOP service offerings")
    add_panel(slide, 6.8, 1.5, 5.8, 4.8, "Catalog item", "Request Employee Access Provisioning\n\nVariables:\n• Employee\n• Department\n• Manager\n• Application/service\n• Requested role\n• Environment\n• Business justification\n\nProduction access requires application-owner approval. The request is fulfilled through tasks and linked to the access-provisioning domain record.", ORANGE, 14)

    # 11 Incident model
    slide = new_slide(prs, "10. Incident Management", "The first actionable alert creates a fully enriched Incident")
    add_image_fit(slide, img("incident.png"), 0.55, 1.4, 6.1, 4.85, "Incident record evidence")
    add_panel(slide, 6.9, 1.45, 5.55, 4.8, "P1–P4 examples", "P1: service unavailable\nP2: HTTP 5xx rate > 5%\nP3: p95 latency > 500ms\nP4: workflow backlog > 50\n\nEach alert is mapped to:\n• Impact/Urgency/Priority\n• Business service\n• CI\n• Caller/integration user\n• Assignment group\n• SLA\n• Work notes and runbook", BLUE, 14)

    # 12 Alert architecture
    slide = new_slide(prs, "11. Alert-to-Incident Architecture", "The live integration path used in the demonstration")
    add_flow(slide, ["EOP Demo Exporter", "Prometheus", "Alertmanager", "ITSM Bridge", "ServiceNow"], 1.5, [TEAL, BLUE, ORANGE, GREEN, BLUE])
    add_flow(slide, ["u_eop_alert_event", "Incident", "Problem", "Known Error", "Change Request"], 3.15, [DARK, BLUE, TEAL, GREEN, ORANGE])
    add_panel(slide, 1.0, 4.75, 3.4, 1.35, "Correlation", "Alertmanager fingerprint prevents duplicate Incidents.", TEAL, 13)
    add_panel(slide, 4.95, 4.75, 3.4, 1.35, "Recurrence", "Three notifications create/associate a Problem.", BLUE, 13)
    add_panel(slide, 8.9, 4.75, 3.4, 1.35, "Governance", "Only Standard/Normal remediation is automated; Emergency is authorized manually.", ORANGE, 13)

    # 13 incident/prob evidence
    slide = new_slide(prs, "12. Incident Correlation and Problem Management", "Recurring alerts become actionable RCA work")
    add_image_fit(slide, img("incidents.png"), 0.55, 1.42, 5.9, 4.75, "Incident list and priority evidence")
    add_image_fit(slide, img("problem.png"), 6.75, 1.42, 5.9, 4.75, "Problem and Known Error evidence")
    add_text(slide, "Required Problem evidence: related Incidents • service/CI • timeline • Five Whys • confirmed cause • workaround • known_error=true", 0.7, 6.45, 11.9, 0.3, 12, MUTED, False, PP_ALIGN.CENTER)

    # 14 change
    slide = new_slide(prs, "13. Change Management and RFC", "Permanent remediation is controlled, linked, and reversible")
    add_image_fit(slide, img("changes.png"), 0.55, 1.45, 5.9, 4.75, "Change request evidence")
    add_panel(slide, 6.8, 1.45, 5.75, 4.8, "RFC content", "• Business justification\n• Related Incident/Problem\n• Service and CI\n• Risk and impact\n• Implementation plan\n• Test/validation plan\n• Maintenance window\n• Backout plan\n• CAB decision\n• Post-implementation review\n\nStandard: pre-approved repeatable model.\nNormal: technical review and CAB.\nEmergency: authorized separately for active P1.", ORANGE, 14)

    # 15 reports
    slide = new_slide(prs, "14. Focused ITSM Reports", "Only the reports needed to prove operational governance")
    add_image_fit(slide, img("incidents report.png"), 0.55, 1.4, 3.95, 2.35, "Incidents by priority")
    add_image_fit(slide, img("problems report.png"), 4.7, 1.4, 3.95, 2.35, "Problems by state")
    add_image_fit(slide, img("changes report.png"), 8.85, 1.4, 3.95, 2.35, "Changes by type")
    add_image_fit(slide, img("sla report.png"), 0.55, 4.05, 3.95, 2.35, "SLA breaches")
    add_image_fit(slide, img("alert report.png"), 4.7, 4.05, 3.95, 2.35, "Alert events by service")
    add_image_fit(slide, img("reports.png"), 8.85, 4.05, 3.95, 2.35, "Report definitions")

    # 16 Demo flow
    slide = new_slide(prs, "15. Demonstration Runbook", "A short, repeatable capstone narrative")
    add_rich_lines(slide, [
        ("1. Baseline", 18, TEAL, True), ("Show Grafana healthy, Prometheus targets up, and no active critical alerts.", 14, WHITE, False),
        ("2. Trigger", 18, ORANGE, True), ("Run one isolated P1–P4 scenario and show the Prometheus alert.", 14, WHITE, False),
        ("3. Incident", 18, BLUE, True), ("Show Alertmanager webhook and the enriched ServiceNow Incident.", 14, WHITE, False),
        ("4. Recurrence", 18, GREEN, True), ("Hold the P4 backlog scenario for repeated notifications; show one Incident, recurrence count, Problem, and Known Error.", 14, WHITE, False),
        ("5. Change", 18, ORANGE, True), ("Show the linked RFC, risk/impact, approval, implementation, validation, and rollback.", 14, WHITE, False),
        ("6. Recovery", 18, TEAL, True), ("Reset the exporter; show resolved alert, recovery work note, and SLO return to baseline.", 14, WHITE, False),
    ], 0.9, 1.45, 11.6, 5.4, 8)

    # 17 submission
    slide = new_slide(prs, "16. Submission Checklist", "Evidence and artifacts for capsule-9")
    add_panel(slide, 0.7, 1.45, 4.0, 4.95, "Documents", "itsm/\n• incident-management.md\n• problem-management.md\n• change-management.md\n• service-catalog.md\n\nservicenow/\n• configuration-notes.md\n• screenshots/\n\nintegration-map.md", BLUE, 15)
    add_panel(slide, 4.9, 1.45, 3.7, 4.95, "ServiceNow proof", "• Update Set\n• Users/groups/roles\n• Services/CIs\n• Custom tables\n• SLAs/schedules\n• Catalog item/variables\n• Email notification\n• Six focused reports\n• P1–P4 Incidents\n• Problem/RCA/Known Error\n• Standard/Normal Change", TEAL, 15)
    add_panel(slide, 8.8, 1.45, 3.8, 4.95, "Narrative", "Explain the distinction:\n\nIncident = restore service\nProblem = remove cause\nKnown Error = confirmed cause/workaround\nChange = governed permanent fix\n\nClose with recovery evidence and SLO/SLA validation.", ORANGE, 15)

    # 18 CI relationships evidence — appended without changing existing slides.
    slide = new_slide(prs, "17. CMDB CI Relationships", "Exact EOP service and CI dependencies created by the relationship script")
    add_image_fit(slide, img("EOP dependencies.png"), 0.55, 1.42, 6.05, 4.95, "EOP dependency relationships")
    add_image_fit(slide, img("CIs.png"), 6.78, 1.42, 5.95, 4.95, "EOP CI inventory referenced by the relationships")
    add_text(slide, "Relationships provide impact analysis: business service → application services → data/event dependencies → Kubernetes runtime.", 0.75, 6.48, 11.8, 0.3, 12, MUTED, False, PP_ALIGN.CENTER)

    # 19 Failure injection and ITSM remediation explanation.
    slide = new_slide(prs, "18. Failure Injection and ITSM Remediation", "How the demo script creates controlled P1–P4 failures and drives the ITIL lifecycle")
    add_panel(slide, 0.55, 1.4, 3.9, 4.9, "eop_demo_exporter.py", "A disposable HTTP Prometheus exporter on :9109.\n\nIt exposes four bounded gauges:\n• service_up\n• http_5xx_rate\n• p95_latency\n• workflow_backlog\n\nPOST /scenario changes only the selected signal. POST /reset returns all metrics to normal.", TEAL, 14)
    add_panel(slide, 4.72, 1.4, 3.9, 4.9, "itsm_scenario_runner.py", "Example commands:\n\nP1: --scenario p1-service-down\nP2: --scenario p2-http-500\nP3: --scenario p3-high-latency\nP4: --scenario p4-workflow-backlog\nChange: --scenario change-candidate\n\nThe runner holds the failure for a bounded duration, then optionally resets it.", BLUE, 14)
    add_panel(slide, 8.89, 1.4, 3.9, 4.9, "app.py — EOP ITSM bridge", "Receives Alertmanager webhooks.\n\n1. Normalizes labels/fingerprint.\n2. Maps service → CI/group/business service.\n3. Creates one Incident.\n4. Updates the same Incident on recurrence.\n5. At threshold 3, creates/links a Problem.\n6. Marks known_error=true and records workaround.\n7. Creates Standard/Normal remediation only when explicitly requested.\n8. Resolves the Incident when the alert clears.", ORANGE, 13)
    add_flow(slide, ["Metric", "Prometheus alert", "Alertmanager", "Incident", "Problem", "Controlled Change", "Recovery"], 6.12, [TEAL, ORANGE, BLUE, BLUE, GREEN, ORANGE, TEAL])
    add_text(slide, "Controlled remediation means the bridge never creates an emergency change automatically. Permanent fixes are linked to a Problem and carry implementation, test, backout, and approval controls.", 0.8, 6.93, 11.8, 0.18, 9, MUTED, False, PP_ALIGN.CENTER)

    prs.save(OUTPUT)
    print(f"Generated {OUTPUT}")


if __name__ == "__main__":
    build()

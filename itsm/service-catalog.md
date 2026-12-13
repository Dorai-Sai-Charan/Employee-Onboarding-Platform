# Service Catalog — Employee Onboarding Platform

## Purpose
The catalog provides a controlled self-service entry point for onboarding, access, workflow, and platform requests.

## Service Offerings

| Offering | Description | Fulfillment owner | Target |
|---|---|---|---:|
| Employee Onboarding Request | Coordinate onboarding tasks and approvals for a new hire | EOP Application Support | 2 business days |
| Employee Access Provisioning | Provision approved application access | EOP Application Support | 1 business day |
| Application Role Request | Request a new or changed application role | EOP Service Desk/Application Support | 3 business days |
| Workflow Support Request | Investigate blocked onboarding or approval workflow | EOP Application Support | 4 business-hour response |
| Platform Environment Request | Request a development/test environment or capacity change | EOP Platform Engineering | 5 business days |

## Catalog Item Definition Matrix

| Item | Eligibility | Required variables | Approval path | Fulfillment group | Target |
|---|---|---|---|---|---:|
| Employee Onboarding Request | HR/Admin | Employee, department, manager, target date | Manager | EOP Application Support | 2 business days |
| Employee Access Provisioning | HR/Admin/Manager | Employee, application, role, environment, justification | Manager + application owner for production | EOP Application Support | 1 business day |
| Application Role Request | Manager/Application owner | Employee, application, requested role, justification | Application owner | EOP Service Desk/Application Support | 3 business days |
| Workflow Support Request | HR/Admin/Manager/IT | Employee/case, stage, impact, description | Resolver group | EOP Application Support | 4 business-hour response |
| Platform Environment Request | Platform/Application owner | Environment, capacity, justification, target date | Technical owner + CAB if change required | EOP Platform Engineering | 5 business days |

## Catalog Item

```text
Request Employee Access Provisioning
```

## Variables

- Employee
- Department
- Manager
- Application/service
- Requested role
- Environment
- Business justification
- Required date
- Data sensitivity

## Request Flow

```text
Requester submits item
→ Validate required variables
→ Manager approval
→ Application-owner approval if required
→ Create fulfillment task
→ Provision access
→ Validate access
→ Complete request
```

Production access must require application-owner approval. Development/UAT access can follow a lower-risk approval path.

## Access Provisioning Approval Matrix

| Request | Approval |
|---|---|
| Development access | Manager approval; application owner when required |
| UAT access | Manager plus application owner |
| Production access | Manager plus application owner and security/data owner when sensitive |
| Privileged role | Change/technical owner and security approval |
| Temporary access | Approval plus expiry date and revocation task |

The requester must not approve their own request. IT must record who fulfilled access and when.

## Fulfillment and Integration Records

```text
Catalog item
→ Request / Requested Item
→ Approval records
→ Fulfillment task
→ u_eop_access_provisioning record
→ Access validation
→ Completion notification
→ Audit entry
```

Access states should include Pending, Approved, In Progress, Fulfilled, Rejected, and Cancelled.

## Catalog SLA

| Request type | Schedule | Start | Pause | Stop | Target | Breach evidence |
|---|---|---|---|---|---:|---|
| Onboarding/access request | Business hours | Request submitted/approved | Missing information or approval wait, if policy allows | Fulfillment complete/closed | Per offering | SLA task and notification |
| Production/privileged access | Business hours | Final approval received | Awaiting requester/vendor | Fulfillment validated | Per offering | Approval and SLA history |

Use a business-hours schedule. Document whether approval waiting pauses the fulfillment SLA. Escalate at 50%, 75%, 90%, and breach.

## Catalog Closure and Audit Evidence

Close only when access is validated, the fulfillment task is complete, the requester is notified, approval history is retained, and the access-provisioning record/audit entry is updated. Revoke temporary access at its expiry.

## Evidence

Capture:

1. Catalog category.
2. Catalog item description.
3. Variables and mandatory flags.
4. Assignment/fulfillment group.
5. Approval flow.
6. A submitted request and resulting fulfillment task.
7. SLA target and timer.

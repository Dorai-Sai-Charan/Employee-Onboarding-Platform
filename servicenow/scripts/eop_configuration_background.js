/*
 * Employee Onboarding Platform (EOP) - ServiceNow Zurich foundation setup
 *
 * Run in: System Definition > Scripts - Background
 * Recommended: run inside an Update Set named "EOP ITSM Capstone".
 *
 * This script is idempotent for named records. It creates project-specific
 * CMDB/service records, two domain custom tables, support groups, group-role
 * mappings for existing users, catalog data, SLA definitions, one notification
 * definition, and a focused report set.
 *
 * It does not replace standard ITSM tables or manipulate Flow Designer
 * internal tables. Create Standard and Normal Change flows in Flow Designer
 * and capture them in the Update Set.
 *
 * Demo users and sample Incident/Problem/Change records are enabled below and
 * are idempotent. Passwords are never created or logged; set them in the UI.
 */
(function () {
  var PREFIX = 'u_eop_';
  var LOG = 'EOP foundation: ';
  var CREATE_DEMO_USERS = true;
  var CREATE_DEMO_RECORDS = true;
  var BUSINESS_SCHEDULE = 'EOP Business Hours';
  var ALWAYS_SCHEDULE = 'EOP 24x7';

  function log(message) { gs.info(LOG + message); }
  function valid(table) { return new GlideRecord(table).isValid(); }
  function first(table, encodedQuery) {
    if (!valid(table)) return null;
    var gr = new GlideRecord(table);
    gr.addEncodedQuery(encodedQuery);
    gr.setLimit(1);
    gr.query();
    return gr.next() ? gr : null;
  }
  function ensure(table, query, values) {
    if (!valid(table)) {
      log('SKIP unavailable table: ' + table);
      return '';
    }
    var existing = first(table, query);
    var gr = existing || new GlideRecord(table);
    if (!existing) gr.initialize();
    Object.keys(values).forEach(function (key) { gr.setValue(key, values[key]); });
    var id = existing ? existing.getUniqueValue() : gr.insert();
    log((existing ? 'Found ' : 'Created ') + table + ' [' + id + ']');
    return id;
  }
  function getId(table, query) {
    var record = first(table, query);
    return record ? record.getUniqueValue() : '';
  }
  function ensureGroup(name, description) {
    return ensure('sys_user_group', 'name=' + name, {
      name: name, description: description, active: true
    });
  }
  function ensureRoleOnGroup(groupId, roleName) {
    if (!groupId || !valid('sys_group_has_role')) return;
    var roleId = getId('sys_user_role', 'name=' + roleName);
    if (!roleId) {
      log('Role not available; assign manually: ' + roleName);
      return;
    }
    ensure('sys_group_has_role', 'group=' + groupId + '^role=' + roleId, {
      group: groupId, role: roleId, include: true
    });
  }
  function ensureTable(name, label) {
    if (!valid('sys_db_object')) return '';
    var existing = first('sys_db_object', 'name=' + name);
    if (existing) return existing.getUniqueValue();
    var taskId = getId('sys_db_object', 'name=task');
    var gr = new GlideRecord('sys_db_object');
    gr.initialize();
    gr.setValue('label', label);
    gr.setValue('name', name);
    gr.setValue('plural', label + 's');
    gr.setValue('super_class', taskId);
    gr.setValue('is_extendable', true);
    gr.setValue('create_access_controls', true);
    var id = gr.insert();
    log('Created custom table ' + name + ' [' + id + ']');
    return id;
  }
  function ensureField(tableName, fieldName, label, type, maxLength) {
    if (!valid('sys_dictionary')) return '';
    var element = fieldName.indexOf('u_') === 0 ? fieldName : 'u_' + fieldName;
    var existing = first('sys_dictionary', 'name=' + tableName + '^element=' + element);
    if (existing) return existing.getUniqueValue();
    var gr = new GlideRecord('sys_dictionary');
    gr.initialize();
    gr.setValue('name', tableName);
    gr.setValue('element', element);
    gr.setValue('column_label', label);
    gr.setValue('internal_type', type);
    if (maxLength) gr.setValue('max_length', maxLength);
    var id = gr.insert();
    log('Created field ' + tableName + '.' + element);
    return id;
  }
  function ensureSchedule(name, description) {
    if (!valid('cmn_schedule')) return '';
    return ensure('cmn_schedule', 'name=' + name, {
      name: name, description: description, type: 'business'
    });
  }
  function ensureReport(title, table, filter, groupBy, aggregate) {
    return ensure('sys_report', 'title=' + title, {
      title: title, table: table, filter: filter, group_by: groupBy || '',
      aggregate: aggregate || '', type: aggregate ? 'Report' : 'List', active: true
    });
  }
  function ensureCatalogVariable(itemId, name, question, type, order, mandatory) {
    return ensure('item_option_new', 'cat_item=' + itemId + '^name=' + name, {
      cat_item: itemId, name: name, question_text: question, type: type,
      order: order, mandatory: mandatory === true
    });
  }
  function ensureChoice(questionId, value, label, order) {
    return ensure('question_choice', 'question=' + questionId + '^value=' + value, {
      question: questionId, value: value, text: label, order: order
    });
  }
  function ensureUser(definition) {
    var userId = ensure('sys_user', 'user_name=' + definition.user_name, {
      user_name: definition.user_name, first_name: definition.first_name,
      last_name: definition.last_name, email: definition.email,
      title: definition.title, active: true, locked_out: false,
      password_needs_reset: true
    });
    log('Set password manually for ' + definition.user_name + '; no password is generated by this script.');
    return userId;
  }
  function ensureGroupMember(userId, groupId) {
    if (userId && groupId && valid('sys_user_grmember')) ensure('sys_user_grmember', 'user=' + userId + '^group=' + groupId, {
      user: userId, group: groupId
    });
  }
  function ensureUserRole(userId, roleName) {
    if (!userId || !valid('sys_user_has_role')) return;
    var roleId = getId('sys_user_role', 'name=' + roleName);
    if (roleId) ensure('sys_user_has_role', 'user=' + userId + '^role=' + roleId, {
      user: userId, role: roleId, state: 'active'
    });
    else log('Role unavailable for user: ' + roleName);
  }
  function ensureDemoIncident(shortDescription, impact, urgency, groupId, ciName) {
    var data = {
      short_description: shortDescription, description: 'EOP capstone evidence incident.',
      impact: impact, urgency: urgency, category: 'software', assignment_group: groupId,
      work_notes: 'Seeded after EOP foundation configuration; replace with live alert evidence during the demo.'
    };
    var ciId = getId('cmdb_ci', 'name=' + ciName);
    if (ciId) data.cmdb_ci = ciId;
    return ensure('incident', 'short_description=' + shortDescription, data);
  }
  function ensureDemoProblem(shortDescription, groupId, incidentId) {
    var data = {
      short_description: shortDescription,
      description: 'Confirmed cause: workflow consumer capacity is below onboarding burst rate.',
      work_notes: 'Known-error workaround: throttle synthetic load and scale workflow consumers.',
      known_error: true, assignment_group: groupId
    };
    if (incidentId) data.related_incidents = incidentId;
    return ensure('problem', 'short_description=' + shortDescription, data);
  }
  function ensureDemoChange(shortDescription, type, groupId, ciName, problemId) {
    var data = {
      short_description: shortDescription, type: type,
      description: 'EOP capstone change linked to the workflow-capacity Problem.',
      justification: 'Reduce recurrence of onboarding workflow backlog.',
      implementation_plan: 'Adjust workflow consumer capacity, deploy, and validate backlog recovery.',
      test_plan: 'Verify workflow completion latency and pending queue return to baseline.',
      backout_plan: 'Restore the previous deployment/configuration and verify service health.',
      risk_impact_analysis: 'Moderate risk; implementation is observable and reversible.',
      assignment_group: groupId
    };
    var ciId = getId('cmdb_ci', 'name=' + ciName);
    if (ciId) data.cmdb_ci = ciId;
    if (problemId) data.description += ' Related problem sys_id: ' + problemId + '.';
    return ensure('change_request', 'short_description=' + shortDescription, data);
  }

  log('Starting EOP foundation configuration.');

  // 1. Support groups and ownership.
  var groups = {};
  groups.serviceDesk = ensureGroup('EOP Service Desk', 'First-line onboarding and access support');
  groups.platform = ensureGroup('EOP Platform Engineering', 'API gateway, Kubernetes and platform operations');
  groups.application = ensureGroup('EOP Application Support', 'Employee, workflow and onboarding application support');
  groups.data = ensureGroup('EOP Data and Messaging', 'Kafka, MySQL and MongoDB support');
  groups.problem = ensureGroup('EOP Problem Management', 'RCA, recurring incidents and known errors');
  groups.cab = ensureGroup('EOP CAB', 'Normal change approval board');
  groups.emergencyCab = ensureGroup('EOP Emergency CAB', 'Emergency change approval board');
  ensureRoleOnGroup(groups.serviceDesk, 'itil');
  ensureRoleOnGroup(groups.platform, 'itil');
  ensureRoleOnGroup(groups.application, 'itil');
  ensureRoleOnGroup(groups.data, 'itil');
  ensureRoleOnGroup(groups.problem, 'problem_admin');
  ensureRoleOnGroup(groups.cab, 'change_manager');
  ensureRoleOnGroup(groups.emergencyCab, 'change_manager');
  log('Users are not created by this script; assign existing users to these groups and roles.');

  // 2. Services and configuration items.
  var services = {};
  if (valid('cmdb_ci_service')) {
    services.platform = ensure('cmdb_ci_service', 'name=Employee Onboarding Platform', {
      name: 'Employee Onboarding Platform', short_description: 'Business service for employee onboarding and access provisioning',
      operational_status: 1, support_group: groups.platform
    });
    services.access = ensure('cmdb_ci_service', 'name=Access Provisioning Service', {
      name: 'Access Provisioning Service', short_description: 'Service for IT access and equipment fulfillment',
      operational_status: 1, support_group: groups.application
    });
    services.workflow = ensure('cmdb_ci_service', 'name=Onboarding Workflow Service', {
      name: 'Onboarding Workflow Service', short_description: 'Tasks, approvals and access-request workflow service',
      operational_status: 1, support_group: groups.application
    });
  } else {
    log('cmdb_ci_service is unavailable; create services manually in CMDB.');
  }
  var ciNames = [
    ['EOP API Gateway', 'Gateway, authentication propagation and rate limiting', groups.platform],
    ['EOP Auth Service', 'Authentication, sessions and roles', groups.application],
    ['EOP Employee Service', 'Employee records and profile completion', groups.application],
    ['EOP Workflow Service', 'Tasks, approvals and access requests', groups.application],
    ['EOP Audit Service', 'Audit logs and notifications', groups.application],
    ['EOP Kafka', 'Event transport for audit and completion events', groups.data],
    ['EOP MySQL', 'Transactional employee and workflow data', groups.data],
    ['EOP MongoDB', 'Audit and notification storage', groups.data],
    ['EOP Kubernetes Cluster', 'Runtime platform for EOP services', groups.platform]
  ];
  ciNames.forEach(function (item) {
    if (valid('cmdb_ci')) ensure('cmdb_ci', 'name=' + item[0], {
      name: item[0], short_description: item[1], install_status: 1,
      support_group: item[2]
    });
  });
  if (valid('service_offering') && services.platform) {
    [
      ['Employee Onboarding Request', 'Coordinate onboarding tasks for a new hire.', services.platform, groups.application],
      ['Employee Access Provisioning', 'Provision approved application access for an employee.', services.access, groups.application],
      ['Application Role Request', 'Request a new or changed application role.', services.access, groups.serviceDesk],
      ['Workflow Support Request', 'Investigate a blocked approval or onboarding workflow.', services.workflow, groups.application],
      ['Platform Environment Request', 'Request a development or test environment for EOP work.', services.platform, groups.platform]
    ].forEach(function (offering) {
      ensure('service_offering', 'name=' + offering[0], {
        name: offering[0], short_description: offering[1], parent: offering[2], support_group: offering[3],
        service_status: 'Operational'
      });
    });
  } else {
    log('service_offering is unavailable or the business service was not created; configure offerings manually.');
  }

  // 3. Two domain-specific tables plus one integration evidence table;
  // standard Incident/Problem/Change/Known Error tables remain OOB.
  var onboardingTable = PREFIX + 'onboarding_case';
  var accessTable = PREFIX + 'access_provisioning';
  var alertEventTable = PREFIX + 'alert_event';
  ensureTable(onboardingTable, 'EOP Onboarding Case');
  ensureTable(accessTable, 'EOP Access Provisioning');
  ensureTable(alertEventTable, 'EOP Alert Event');
  [
    ['employee_id', 'Employee ID', 'integer', 20], ['department', 'Department', 'string', 100],
    ['manager_user_id', 'Manager User ID', 'integer', 20], ['onboarding_type', 'Onboarding Type', 'string', 60],
    ['current_milestone', 'Current Milestone', 'string', 80], ['target_completion_date', 'Target Completion Date', 'glide_date', 40],
    ['status', 'Status', 'string', 40], ['completion_percentage', 'Completion Percentage', 'integer', 3],
    ['related_request', 'Related Request', 'reference', 40], ['related_incident', 'Related Incident', 'reference', 40]
  ].forEach(function (field) { ensureField(onboardingTable, field[0], field[1], field[2], field[3]); });
  [
    ['employee_id', 'Employee ID', 'integer', 20], ['application_name', 'Application Name', 'string', 120],
    ['requested_role', 'Requested Role', 'string', 80], ['environment', 'Environment', 'string', 40],
    ['approval_status', 'Approval Status', 'string', 40], ['provisioning_status', 'Provisioning Status', 'string', 40],
    ['requested_date', 'Requested Date', 'glide_date', 40], ['fulfilled_date', 'Fulfilled Date', 'glide_date', 40],
    ['fulfilled_by_user_id', 'Fulfilled By User ID', 'integer', 20], ['related_request_item', 'Related Request Item', 'reference', 40],
    ['related_incident', 'Related Incident', 'reference', 40]
  ].forEach(function (field) { ensureField(accessTable, field[0], field[1], field[2], field[3]); });
  [
    ['alert_key', 'Alert Key', 'string', 80], ['alert_name', 'Alert Name', 'string', 160],
    ['status', 'Status', 'string', 40], ['severity', 'Severity', 'string', 40],
    ['service_name', 'Service Name', 'string', 120], ['instance', 'Instance', 'string', 160],
    ['fingerprint', 'Alertmanager Fingerprint', 'string', 160], ['starts_at', 'Starts At', 'string', 80],
    ['ends_at', 'Ends At', 'string', 80], ['incident_number', 'Incident Number', 'string', 40],
    ['problem_number', 'Problem Number', 'string', 40], ['recurrence_count', 'Recurrence Count', 'integer', 10],
    ['processed', 'Processed', 'boolean', 10], ['payload_json', 'Payload JSON', 'string', 4000]
  ].forEach(function (field) { ensureField(alertEventTable, field[0], field[1], field[2], field[3]); });

  // 4. Schedules and incident SLAs. Add schedule spans in the UI if the shell is new.
  var businessSchedule = ensureSchedule(BUSINESS_SCHEDULE, 'EOP Monday-Friday business-hours schedule; verify schedule spans in the UI.');
  var alwaysSchedule = ensureSchedule(ALWAYS_SCHEDULE, 'EOP 24x7 schedule; verify schedule spans in the UI.');
  [
    ['EOP P1 Incident Response', '1', '1970-01-01 00:15:00', alwaysSchedule],
    ['EOP P2 Incident Response', '2', '1970-01-01 00:30:00', alwaysSchedule],
    ['EOP P3 Incident Response', '3', '1970-01-01 04:00:00', businessSchedule],
    ['EOP P4 Incident Response', '4', '1970-01-01 08:00:00', businessSchedule]
  ].forEach(function (sla) {
    ensure('contract_sla', 'name=' + sla[0], {
      name: sla[0], collection: 'incident', type: 'SLA',
      start_condition: 'active=true^priority=' + sla[1], pause_condition: 'state=3',
      stop_condition: 'state=6', duration: sla[2], schedule: sla[3], active: true
    });
  });

  // 5. Service catalog item and variables.
  if (valid('sc_catalog') && valid('sc_category') && valid('sc_cat_item')) {
    var catalogId = getId('sc_catalog', 'title=Service Catalog');
    var categoryId = ensure('sc_category', 'title=EOP Platform Services', {
      title: 'EOP Platform Services', sc_catalog: catalogId, active: true,
      description: 'Employee onboarding, access and workflow services'
    });
    var itemId = ensure('sc_cat_item', 'name=Request Employee Access Provisioning', {
      name: 'Request Employee Access Provisioning', category: categoryId,
      short_description: 'Request approved application access for an employee',
      description: 'Request access for a new hire or existing employee.', active: true
    });
    ensureCatalogVariable(itemId, 'employee_id', 'Employee', 6, 100, true);
    ensureCatalogVariable(itemId, 'department', 'Department', 6, 200, true);
    ensureCatalogVariable(itemId, 'manager', 'Manager', 6, 300, true);
    var roleQuestion = ensureCatalogVariable(itemId, 'requested_role', 'Requested Role', 5, 400, true);
    ensureChoice(roleQuestion, 'application_user', 'Application User', 100);
    ensureChoice(roleQuestion, 'manager_approver', 'Manager Approver', 200);
    ensureChoice(roleQuestion, 'it_support', 'IT Support', 300);
    var envQuestion = ensureCatalogVariable(itemId, 'environment', 'Environment', 5, 500, true);
    ensureChoice(envQuestion, 'development', 'Development', 100);
    ensureChoice(envQuestion, 'uat', 'UAT', 200);
    ensureChoice(envQuestion, 'production', 'Production', 300);
    ensureCatalogVariable(itemId, 'business_justification', 'Business Justification', 2, 600, true);
  }

  // 6. One focused incident notification. Verify recipients in the UI.
  if (valid('sysevent_register')) ensure('sysevent_register', 'name=eop.incident.created', {
    name: 'eop.incident.created', table: 'incident', fired_by: 'EOP Incident Integration'
  });
  if (valid('sysevent_email_action')) ensure('sysevent_email_action', 'name=EOP P1 P2 Incident Notification', {
    name: 'EOP P1 P2 Incident Notification', collection: 'incident',
    event_name: 'eop.incident.created', condition: 'priority=1^ORpriority=2',
    active: true, subject: 'EOP ${number} ${priority} incident created'
  });

  // 7. Focused operational reports only.
  ensureReport('EOP Open Incidents by Priority', 'incident', 'active=true', 'priority', 'count');
  ensureReport('EOP SLA Breaches', 'task_sla', 'stage=breached^taskISNOTEMPTY', 'task', 'count');
  ensureReport('EOP Open Problems by State', 'problem', 'active=true', 'state', 'count');
  ensureReport('EOP Changes by Type', 'change_request', 'active=true', 'type', 'count');
  ensureReport('EOP Access Provisioning by Status', accessTable, 'active=true', 'u_provisioning_status', 'count');
  ensureReport('EOP Alert Events by Service', alertEventTable, 'active=true', 'u_service_name', 'count');

  if (valid('sys_dashboard')) ensure('sys_dashboard', 'name=EOP ITSM Operations', {
    name: 'EOP ITSM Operations', title: 'EOP ITSM Operations', active: true
  });

  // 8. Optional demo users and role/group tagging. Passwords must be set in the UI.
  var demoUsers = {};
  if (CREATE_DEMO_USERS) {
    demoUsers.serviceDesk = ensureUser({user_name: 'eop.service.desk', first_name: 'EOP', last_name: 'Service Desk', email: 'eop.service.desk@example.invalid', title: 'Service Desk Analyst'});
    demoUsers.platform = ensureUser({user_name: 'eop.platform.engineer', first_name: 'EOP', last_name: 'Platform Engineer', email: 'eop.platform.engineer@example.invalid', title: 'Platform Engineer'});
    demoUsers.problem = ensureUser({user_name: 'eop.problem.manager', first_name: 'EOP', last_name: 'Problem Manager', email: 'eop.problem.manager@example.invalid', title: 'Problem Manager'});
    demoUsers.change = ensureUser({user_name: 'eop.change.manager', first_name: 'EOP', last_name: 'Change Manager', email: 'eop.change.manager@example.invalid', title: 'Change Manager'});
    ensureGroupMember(demoUsers.serviceDesk, groups.serviceDesk); ensureUserRole(demoUsers.serviceDesk, 'itil');
    ensureGroupMember(demoUsers.platform, groups.platform); ensureUserRole(demoUsers.platform, 'itil');
    ensureGroupMember(demoUsers.problem, groups.problem); ensureUserRole(demoUsers.problem, 'problem_admin');
    ensureGroupMember(demoUsers.change, groups.cab); ensureUserRole(demoUsers.change, 'change_manager');
  }

  // 9. Optional deterministic evidence records. Standard Incident, Problem,
  // Change, and Problem.known_error are used; no duplicate known-error table.
  if (CREATE_DEMO_RECORDS) {
    var demoIncident = ensureDemoIncident('EOP DEMO - Workflow Service Unavailable', '1', '1', groups.platform, 'EOP Workflow Service');
    var demoProblem = ensureDemoProblem('EOP DEMO - Workflow consumer capacity issue', groups.problem, demoIncident);
    ensureDemoChange('EOP DEMO - Standard workflow capacity validation', 'standard', groups.platform, 'EOP Workflow Service', demoProblem);
    ensureDemoChange('EOP DEMO - Normal workflow consumer capacity change', 'normal', groups.cab, 'EOP Workflow Service', demoProblem);
  }

  log('Foundation setup complete.');
  log('Manual next steps: set demo-user passwords, verify CIs/service relationships, add schedule spans, configure notification recipients, create Standard and Normal Change Flow Designer flows, and add the focused reports as dashboard widgets.');
})();

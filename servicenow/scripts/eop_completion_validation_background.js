/*
 * EOP ITSM completion validation - read-only
 * Run in System Definition > Scripts - Background.
 * This script does not create, update, or delete records.
 */
(function () {
  var LOG = 'EOP validation: ';
  function log(message) { gs.info(LOG + message); }
  function valid(table) { return new GlideRecord(table).isValid(); }
  function count(table, query) {
    if (!valid(table)) return -1;
    var gr = new GlideRecord(table);
    if (query) gr.addEncodedQuery(query);
    gr.query();
    return gr.getRowCount();
  }
  function first(table, query, fields) {
    if (!valid(table)) return null;
    var gr = new GlideRecord(table);
    gr.addEncodedQuery(query);
    gr.setLimit(1);
    gr.query();
    if (!gr.next()) return null;
    var result = {};
    fields.forEach(function (field) { result[field] = gr.isValidField(field) ? String(gr.getValue(field)) : '[field unavailable]'; });
    return result;
  }
  function checkTable(table) {
    log('TABLE ' + table + ': ' + (valid(table) ? 'PRESENT' : 'MISSING'));
  }

  log('Read-only EOP completion validation started.');
  log('GROUPS=' + count('sys_user_group', 'nameSTARTSWITHEOP'));
  log('DEMO_USERS=' + count('sys_user', 'user_nameSTARTSWITHeop.'));
  log('GROUP_MEMBERSHIPS=' + count('sys_user_grmember', 'group.nameSTARTSWITHEOP'));
  log('USER_ROLES=' + count('sys_user_has_role', 'user.user_nameSTARTSWITHeop.'));

  checkTable('u_eop_onboarding_case');
  checkTable('u_eop_access_provisioning');
  checkTable('u_eop_alert_event');
  log('CUSTOM_TABLE_ACLS=' + count('sys_security_acl', 'nameSTARTSWITHu_eop_'));
  log('CUSTOM_TABLE_FIELDS=' + count('sys_dictionary', 'nameSTARTSWITHu_eop_'));

  log('SLA_COUNT=' + count('contract_sla', 'nameSTARTSWITHEOP'));
  log('SCHEDULES=' + count('cmn_schedule', 'nameSTARTSWITHEOP'));
  log('SCHEDULE_SPANS=' + count('cmn_schedule_span', 'schedule.nameSTARTSWITHEOP'));

  var notification = first('sysevent_email_action', 'name=EOP P1 P2 Incident Notification', ['name', 'active', 'event_name', 'recipient_fields']);
  log('NOTIFICATION=' + JSON.stringify(notification || {status: 'MISSING'}));
  log('NOTIFICATION_RECIPIENTS=' + count('sys_email', 'subjectLIKEEOP'));

  log('STANDARD_CHANGE_FLOW=' + count('sys_hub_flow', 'name=EOP Standard Change Approval'));
  log('NORMAL_CHANGE_FLOW=' + count('sys_hub_flow', 'name=EOP Normal Change CAB Approval'));
  log('KNOWN_ERROR_FIELD=' + count('sys_dictionary', 'name=problem^element=known_error'));
  log('KNOWN_ERROR_PROBLEMS=' + count('problem', 'known_error=true^assignment_group.nameSTARTSWITHEOP'));
  log('PROBLEMS_WITH_INCIDENT_LINK=' + count('incident', 'problem_idISNOTEMPTY^assignment_group.nameSTARTSWITHEOP'));
  log('CHANGES=' + count('change_request', 'short_descriptionSTARTSWITHEOP'));
  log('CHANGES_WITH_PARENT=' + count('change_request', 'parentISNOTEMPTY^short_descriptionSTARTSWITHEOP'));
  log('ALERT_EVENTS=' + count('u_eop_alert_event'));
  log('REPORTS=' + count('sys_report', 'titleSTARTSWITHEOP'));
  log('DASHBOARD=' + count('sys_dashboard', 'name=EOP ITSM Operations'));
  log('Validation complete. Use the counts above as a screenshot/evidence checklist.');
})();

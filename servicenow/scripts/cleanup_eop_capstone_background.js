/*
 * EOP Capstone cleanup for ServiceNow Zurich.
 *
 * SAFETY:
 * 1. Run once with EXECUTE = false to review the planned counts.
 * 2. Set EXECUTE = true only after reviewing the output.
 * 3. This targets EOP-named capstone configuration plus the records created
 *    by the demo bridge ([AUTO], recurring alert, and Remediate records).
 * 4. Take an instance backup/update-set export before execution.
 *
 * Run in: System Definition > Scripts - Background
 */
(function () {
  var EXECUTE = false;
  var PREFIX = 'u_eop_itsm_';
  var LEGACY_PREFIX = 'x_eop_itsm_';
  var LOG = 'EOP cleanup: ';
  var deleted = 0;

  function log(message) { gs.info(LOG + message); }
  function valid(table) {
    var gr = new GlideRecord(table);
    return gr.isValid();
  }
  function remove(table, encodedQuery) {
    if (!valid(table)) {
      log('Skip unavailable table: ' + table);
      return;
    }
    var gr = new GlideRecord(table);
    gr.addEncodedQuery(encodedQuery);
    gr.query();
    var count = 0;
    while (gr.next()) {
      log((EXECUTE ? 'Delete ' : 'Would delete ') + table + ': ' + gr.getDisplayValue());
      if (EXECUTE) {
        gr.deleteRecord();
        deleted++;
      }
      count++;
    }
    log((EXECUTE ? 'Deleted ' : 'Planned ') + count + ' from ' + table);
  }
  function removeAll(table) {
    if (!valid(table)) {
      log('Skip unavailable table: ' + table);
      return;
    }
    var gr = new GlideRecord(table);
    gr.query();
    var count = 0;
    while (gr.next()) {
      log((EXECUTE ? 'Delete ' : 'Would delete ') + table + ': ' + gr.getDisplayValue());
      if (EXECUTE) {
        gr.deleteRecord();
        deleted++;
      }
      count++;
    }
    log((EXECUTE ? 'Deleted ' : 'Planned ') + count + ' from ' + table);
  }

  log('Mode: ' + (EXECUTE ? 'EXECUTE DELETE' : 'DRY RUN ONLY'));
  if (!EXECUTE) log('Set EXECUTE = true after reviewing this output.');

  // Runtime records created by the deterministic seed and alert bridge.
  remove('incident', 'short_descriptionLIKE[EOP CAPSTONE]^ORshort_descriptionLIKE[AUTO]');
  remove('problem', 'short_descriptionLIKE[EOP CAPSTONE]^ORshort_descriptionLIKERecurring alert');
  remove('change_request', 'short_descriptionLIKE[EOP CAPSTONE]^ORshort_descriptionLIKERemediate');

  // Custom table rows must be removed before their table definitions.
  removeAll(PREFIX + 'alert_event');
  removeAll(PREFIX + 'known_error');
  removeAll(PREFIX + 'slo_sla_mapping');
  removeAll(LEGACY_PREFIX + 'alert_event');
  removeAll(LEGACY_PREFIX + 'known_error');
  removeAll(LEGACY_PREFIX + 'slo_sla_mapping');

  // Reports, dashboard, email rule, SLAs, catalog item/variables, and groups.
  remove('sys_report', 'titleLIKEEOP^ORtable=' + PREFIX + 'alert_event^ORtable=' + PREFIX + 'known_error^ORtable=' + PREFIX + 'slo_sla_mapping^ORtable=' + LEGACY_PREFIX + 'alert_event^ORtable=' + LEGACY_PREFIX + 'known_error^ORtable=' + LEGACY_PREFIX + 'slo_sla_mapping');
  remove('sys_dashboard', 'name=EOP ITSM Operations');
  remove('sysevent_email_action', 'nameLIKEEOP');
  remove('contract_sla', 'nameLIKEEOP');
  remove('sc_cat_item', 'name=Request Employee Access Provisioning');
  remove('sc_category', 'title=EOP Platform Services');
  remove('sys_user_group', 'nameSTARTSWITHEOP');

  // Remove dictionary fields and table definitions last.
  remove('sys_dictionary', 'nameSTARTSWITH' + PREFIX + '^ORnameSTARTSWITH' + LEGACY_PREFIX);
  remove('sys_db_object', 'nameSTARTSWITH' + PREFIX + '^ORnameSTARTSWITH' + LEGACY_PREFIX);

  log('Finished. Records affected: ' + deleted);
  if (!EXECUTE) log('No records were changed because EXECUTE=false.');
})();

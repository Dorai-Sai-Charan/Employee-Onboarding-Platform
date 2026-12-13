/*
 * EOP Focused Report and Dashboard Generator for ServiceNow Zurich
 *
 * Run in: System Definition > Scripts - Background
 * Recommended Update Set: EOP ITSM Capstone
 *
 * This script creates/updates six focused visual reports with explicit
 * COUNT aggregation, group-by fields, filters, titles, and descriptions.
 * It also creates/updates the EOP ITSM Operations dashboard shell.
 *
 * Dashboard widget metadata differs by ServiceNow release/plugins. The script
 * attempts a guarded widget insert when sys_dashboard_widget is available;
 * otherwise add the six existing reports from the dashboard UI.
 */
(function () {
  var LOG = 'EOP reports: ';
  var DASHBOARD_NAME = 'EOP ITSM Operations';

  function log(message) { gs.info(LOG + message); }
  function valid(table) { return new GlideRecord(table).isValid(); }
  function setIfValid(gr, field, value) {
    if (gr.isValidField(field) && value !== undefined && value !== null) gr.setValue(field, value);
  }
  function first(table, query) {
    if (!valid(table)) return null;
    var gr = new GlideRecord(table);
    gr.addEncodedQuery(query);
    gr.setLimit(1);
    gr.query();
    return gr.next() ? gr : null;
  }
  function ensureReport(definition) {
    if (!valid('sys_report')) {
      log('sys_report is unavailable.');
      return '';
    }
    var existing = first('sys_report', 'title=' + definition.title);
    var gr = existing || new GlideRecord('sys_report');
    if (!existing) gr.initialize();
    setIfValid(gr, 'title', definition.title);
    setIfValid(gr, 'table', definition.table);
    setIfValid(gr, 'type', definition.type);
    setIfValid(gr, 'field', definition.field);
    setIfValid(gr, 'group_by', definition.group_by);
    setIfValid(gr, 'filter', definition.filter);
    setIfValid(gr, 'operation', 'COUNT');
    setIfValid(gr, 'aggregate', 'COUNT');
    setIfValid(gr, 'compute_type', 'COUNT');
    setIfValid(gr, 'trend_field', definition.trend_field);
    setIfValid(gr, 'interval', definition.interval);
    setIfValid(gr, 'chart_title', definition.title);
    setIfValid(gr, 'description', definition.description);
    setIfValid(gr, 'user', 'GLOBAL');
    setIfValid(gr, 'is_published', true);
    setIfValid(gr, 'active', true);
    var id = existing ? gr.update() : gr.insert();
    log((existing ? 'Updated ' : 'Created ') + definition.title + ' [' + id + ']');
    return existing ? existing.getUniqueValue() : id;
  }
  function ensureDashboard() {
    if (!valid('sys_dashboard')) return '';
    var existing = first('sys_dashboard', 'name=' + DASHBOARD_NAME);
    var gr = existing || new GlideRecord('sys_dashboard');
    if (!existing) gr.initialize();
    setIfValid(gr, 'name', DASHBOARD_NAME);
    setIfValid(gr, 'title', DASHBOARD_NAME);
    setIfValid(gr, 'active', true);
    var id = existing ? gr.update() : gr.insert();
    log('Dashboard ' + (existing ? 'updated' : 'created') + ': ' + DASHBOARD_NAME);
    return existing ? existing.getUniqueValue() : id;
  }
  function ensureDashboardTab(dashboardId) {
    if (!dashboardId || !valid('sys_dashboard_tab')) return '';
    var existing = first('sys_dashboard_tab', 'dashboard=' + dashboardId + '^name=EOP ITSM Overview');
    var gr = existing || new GlideRecord('sys_dashboard_tab');
    if (!existing) gr.initialize();
    setIfValid(gr, 'dashboard', dashboardId);
    setIfValid(gr, 'name', 'EOP ITSM Overview');
    setIfValid(gr, 'order', 100);
    var id = existing ? gr.update() : gr.insert();
    log('Dashboard tab ' + (existing ? 'updated' : 'created') + ': EOP ITSM Overview');
    return existing ? existing.getUniqueValue() : id;
  }
  function tryCreateWidget(dashboardId, tabId, reportId, title, order) {
    if (!dashboardId || !reportId || !valid('sys_dashboard_widget')) return false;
    try {
      var existing = first('sys_dashboard_widget', 'dashboard=' + dashboardId + '^title=' + title);
      var gr = existing || new GlideRecord('sys_dashboard_widget');
      if (!existing) gr.initialize();
      setIfValid(gr, 'dashboard', dashboardId);
      setIfValid(gr, 'tab', tabId);
      setIfValid(gr, 'tab_id', tabId);
      setIfValid(gr, 'title', title);
      setIfValid(gr, 'report', reportId);
      setIfValid(gr, 'report_id', reportId);
      setIfValid(gr, 'order', order);
      setIfValid(gr, 'widget_type', 'report');
      var id = existing ? gr.update() : gr.insert();
      log('Dashboard widget ' + (existing ? 'updated' : 'created') + ': ' + title + ' [' + id + ']');
      return true;
    } catch (error) {
      log('Dashboard widget metadata is not compatible; add manually: ' + title + ' (' + error.message + ')');
      return false;
    }
  }

  var reports = [
    {
      title: 'EOP Open Incidents by Priority', table: 'incident', type: 'donut', field: 'priority', group_by: 'priority',
      filter: 'active=true^assignment_group.nameSTARTSWITHEOP',
      description: 'Open EOP incidents grouped by ServiceNow priority.'
    },
    {
      title: 'EOP SLA Breaches', table: 'task_sla', type: 'bar', field: 'sla', group_by: 'sla',
      filter: 'has_breached=true^taskISNOTEMPTY^ta  sk.assignment_group.nameSTARTSWITHEOP',
      description: 'Breached SLA tasks for EOP-owned records.'
    },
    {
      title: 'EOP Open Problems by State', table: 'problem', type: 'donut', field: 'state', group_by: 'state',
      filter: 'active=true^assignment_group.nameSTARTSWITHEOP',
      description: 'Open EOP Problems grouped by lifecycle state.'
    },
    {
      title: 'EOP Changes by Type', table: 'change_request', type: 'bar', field: 'type', group_by: 'type',
      filter: 'active=true^assignment_group.nameSTARTSWITHEOP',
      description: 'Active EOP Standard, Normal, and Emergency Changes.'
    },
    {
      title: 'EOP Access Provisioning by Status', table: 'u_eop_access_provisioning', type: 'donut',
      field: 'u_provisioning_status', group_by: 'u_provisioning_status', filter: 'active=true',
      description: 'Domain access-provisioning records grouped by fulfillment status.'
    },
    {
      title: 'EOP Alert Events by Service', table: 'u_eop_alert_event', type: 'bar',
      field: 'u_service_name', group_by: 'u_service_name', filter: 'u_status=firing',
      description: 'Active Alertmanager events grouped by EOP service.'
    }
  ];

  log('Generating six focused EOP reports with COUNT aggregation.');
  var dashboardId = ensureDashboard();
  var tabId = ensureDashboardTab(dashboardId);
  for (var index = 0; index < reports.length; index++) {
    var definition = reports[index];
    var reportId = ensureReport(definition);
    if (!tryCreateWidget(dashboardId, tabId, reportId, definition.title, (index + 1) * 100)) {
      log('Add manually to EOP ITSM Operations dashboard: ' + definition.title);
    }
  }
  log('Report generation complete. Open each report once in Reports > View/Run to confirm its chart and filter rendering.');
})();

/*
 * EOP CMDB relationship generator for ServiceNow Zurich
 *
 * Run in: System Definition > Scripts - Background
 * Recommended: EOP ITSM Capstone Update Set, global scope.
 *
 * This script uses exact EOP display names from
 * eop_configuration_background.js. It will not fuzzy-match or create missing
 * CIs/services. Missing names and relationship types are logged and skipped.
 * It is idempotent: existing cmdb_rel_ci records are not duplicated.
 *
 * Relationship direction:
 *   parent --relationship--> child
 *
 * Set EXECUTE = false for a validation-only run. Set EXECUTE = true to insert.
 */
(function () {
  var EXECUTE = true;
  var LOG = 'EOP CMDB relationships: ';
  var created = 0;
  var existing = 0;
  var skipped = 0;

  function log(message) { gs.info(LOG + message); }
  function valid(table) { return new GlideRecord(table).isValid(); }
  function exact(table, field, value) {
    if (!valid(table)) return null;
    var gr = new GlideRecord(table);
    gr.addQuery(field, value);
    gr.setLimit(2);
    gr.query();
    if (!gr.next()) return null;
    var firstId = gr.getUniqueValue();
    if (gr.next()) {
      log('[AMBIGUOUS] ' + table + '.' + field + ' = ' + value + '; relationship skipped.');
      return null;
    }
    var result = new GlideRecord(table);
    result.get(firstId);
    return result;
  }
  function resolveCi(name) {
    var ci = exact('cmdb_ci', 'name', name);
    if (!ci) log('[MISSING CI/SERVICE] Exact name not found: ' + name);
    return ci;
  }
  function resolveType(name) {
    var type = exact('cmdb_rel_type', 'name', name);
    if (!type) log('[MISSING RELATIONSHIP TYPE] Exact type not found: ' + name);
    return type;
  }
  function addRelationship(parentName, relationshipName, childName) {
    var parent = resolveCi(parentName);
    var child = resolveCi(childName);
    var type = resolveType(relationshipName);
    if (!parent || !child || !type) {
      skipped++;
      log('[SKIPPED] ' + parentName + ' --' + relationshipName + '--> ' + childName);
      return;
    }
    if (!valid('cmdb_rel_ci')) {
      skipped++;
      log('[SKIPPED] cmdb_rel_ci is unavailable.');
      return;
    }
    var existingRel = new GlideRecord('cmdb_rel_ci');
    existingRel.addQuery('parent', parent.getUniqueValue());
    existingRel.addQuery('child', child.getUniqueValue());
    existingRel.addQuery('type', type.getUniqueValue());
    existingRel.setLimit(1);
    existingRel.query();
    if (existingRel.next()) {
      existing++;
      log('[EXISTS] ' + parentName + ' --' + relationshipName + '--> ' + childName);
      return;
    }
    if (!EXECUTE) {
      skipped++;
      log('[DRY RUN] Would create: ' + parentName + ' --' + relationshipName + '--> ' + childName);
      return;
    }
    var rel = new GlideRecord('cmdb_rel_ci');
    rel.initialize();
    rel.setWorkflow(false);
    rel.setValue('parent', parent.getUniqueValue());
    rel.setValue('child', child.getUniqueValue());
    rel.setValue('type', type.getUniqueValue());
    var id = rel.insert();
    if (id) {
      created++;
      log('[CREATED] ' + parentName + ' --' + relationshipName + '--> ' + childName + ' [' + id + ']');
    } else {
      skipped++;
      log('[ERROR] Insert failed: ' + parentName + ' --' + relationshipName + '--> ' + childName);
    }
  }

  log('Mode: ' + (EXECUTE ? 'EXECUTE' : 'VALIDATE/DRY RUN'));
  log('Exact names only; no CI or service records will be created by this script.');

  var DEPENDS = 'Depends on::Used by';
  var USES = 'Uses::Used by';
  var RUNS_ON = 'Runs on::Runs';

  // Business service dependency map.
  var businessDependencies = [
    ['Employee Onboarding Platform', DEPENDS, 'Access Provisioning Service'],
    ['Employee Onboarding Platform', DEPENDS, 'Onboarding Workflow Service'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP API Gateway'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP Auth Service'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP Employee Service'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP Workflow Service'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP Audit Service'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP Kafka'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP MySQL'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP MongoDB'],
    ['Employee Onboarding Platform', DEPENDS, 'EOP Kubernetes Cluster'],
    ['Access Provisioning Service', DEPENDS, 'EOP API Gateway'],
    ['Access Provisioning Service', DEPENDS, 'EOP Auth Service'],
    ['Access Provisioning Service', DEPENDS, 'EOP Workflow Service'],
    ['Access Provisioning Service', DEPENDS, 'EOP Employee Service'],
    ['Access Provisioning Service', DEPENDS, 'EOP Kafka'],
    ['Access Provisioning Service', DEPENDS, 'EOP MySQL'],
    ['Onboarding Workflow Service', DEPENDS, 'EOP API Gateway'],
    ['Onboarding Workflow Service', DEPENDS, 'EOP Workflow Service'],
    ['Onboarding Workflow Service', DEPENDS, 'EOP Employee Service'],
    ['Onboarding Workflow Service', DEPENDS, 'EOP Auth Service'],
    ['Onboarding Workflow Service', DEPENDS, 'EOP Kafka'],
    ['Onboarding Workflow Service', DEPENDS, 'EOP MySQL']
  ];

  // Runtime service-to-service and service-to-data dependencies.
  var runtimeDependencies = [
    ['EOP API Gateway', USES, 'EOP Auth Service'],
    ['EOP API Gateway', USES, 'EOP Employee Service'],
    ['EOP API Gateway', USES, 'EOP Workflow Service'],
    ['EOP API Gateway', USES, 'EOP Audit Service'],
    ['EOP Auth Service', USES, 'EOP MySQL'],
    ['EOP Auth Service', USES, 'EOP Kafka'],
    ['EOP Employee Service', USES, 'EOP MySQL'],
    ['EOP Employee Service', USES, 'EOP Auth Service'],
    ['EOP Employee Service', USES, 'EOP Kafka'],
    ['EOP Workflow Service', USES, 'EOP MySQL'],
    ['EOP Workflow Service', USES, 'EOP Employee Service'],
    ['EOP Workflow Service', USES, 'EOP Auth Service'],
    ['EOP Workflow Service', USES, 'EOP Kafka'],
    ['EOP Audit Service', USES, 'EOP MongoDB'],
    ['EOP Audit Service', USES, 'EOP Kafka']
  ];

  // Hosting relationships.
  var hosting = [
    ['EOP API Gateway', RUNS_ON, 'EOP Kubernetes Cluster'],
    ['EOP Auth Service', RUNS_ON, 'EOP Kubernetes Cluster'],
    ['EOP Employee Service', RUNS_ON, 'EOP Kubernetes Cluster'],
    ['EOP Workflow Service', RUNS_ON, 'EOP Kubernetes Cluster'],
    ['EOP Audit Service', RUNS_ON, 'EOP Kubernetes Cluster'],
    ['EOP Kafka', RUNS_ON, 'EOP Kubernetes Cluster'],
    ['EOP MySQL', RUNS_ON, 'EOP Kubernetes Cluster'],
    ['EOP MongoDB', RUNS_ON, 'EOP Kubernetes Cluster']
  ];

  businessDependencies.concat(runtimeDependencies).concat(hosting).forEach(function (item) {
    addRelationship(item[0], item[1], item[2]);
  });

  log('Finished. Created=' + created + ', Existing=' + existing + ', Skipped=' + skipped + '.');
  log('Review CMDB > CI Relationships and the service/CI Related Lists before taking evidence screenshots.');
})();

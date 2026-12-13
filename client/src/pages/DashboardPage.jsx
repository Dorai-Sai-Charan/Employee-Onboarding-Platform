import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../api/AuthContext';
import StatCard, { statusPillClass } from '../components/StatCard';
import Icon, { Avatar } from '../components/Icon';

function timeAgo(iso) {
  const diffMs = Date.now() - new Date(iso).getTime();
  const mins = Math.round(diffMs / 60000);
  if (mins < 1) return 'just now';
  if (mins < 60) return mins + 'm ago';
  const hours = Math.round(mins / 60);
  if (hours < 24) return hours + 'h ago';
  return Math.round(hours / 24) + 'd ago';
}

export default function DashboardPage() {
  const auth = useAuth();
  const navigate = useNavigate();
  const role = auth.user.role;
  const canSeeAccessQueue = role === 'HR_ADMIN' || role === 'IT';
  const canSeeActivityFeed = role === 'HR_ADMIN';
  const [summary, setSummary] = useState(null);
  const [activity, setActivity] = useState([]);
  const [pendingAccess, setPendingAccess] = useState([]);

  useEffect(() => {
    auth.client.get('/dashboard/summary').then(({ data }) => setSummary(data));
    if (canSeeActivityFeed) {
      auth.auditClient.get('/audit-log').then(({ data }) => setActivity(data.slice(0, 8))).catch(() => setActivity([]));
    }
    if (canSeeAccessQueue) {
      auth.client.get('/access-requests', { params: { status: 'PENDING' } }).then(({ data }) => setPendingAccess(data.slice(0, 6))).catch(() => setPendingAccess([]));
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [auth.user.userId]);

  if (!summary) {
    return <div className="content"><p className="empty-state">Loading...</p></div>;
  }

  const employees = summary.employees;
  const activeCount = employees.filter((e) => e.status === 'IN_PROGRESS').length;
  const avgReadiness = employees.length === 0 ? 0 : Math.round(
    employees.reduce((sum, e) => sum + (e.profileCompletionPct + e.taskCompletionPct + e.approvalCompletionPct + e.accessCompletionPct) / 4, 0) / employees.length,
  );
  const canSeeEmployeesPage = role === 'HR_ADMIN' || role === 'IT' || role === 'MANAGER';
  const showSecondaryRow = canSeeActivityFeed || canSeeAccessQueue;

  return (
    <div className="content">
      <div className="topbar">
        <div>
          <h1>Onboarding Overview</h1>
          <div className="sub">Case progress, approvals, and access provisioning across every employee.</div>
        </div>
        {role === 'HR_ADMIN' && <Link className="btn primary" to="/employees"><Icon name="plus" />New Employee</Link>}
      </div>

      <div className="stat-grid">
        <StatCard label="Total Employees" value={employees.length} icon="user" />
        <StatCard label="Active Cases" value={activeCount} icon="briefcase" />
        <StatCard label="Pending Approvals" value={summary.pendingApprovalCount} icon="checkSquare" tone="accent" />
        <StatCard label="Day-1 Readiness" value={avgReadiness} suffix="%" icon="grid" />
      </div>

      <div className="panel">
        <div className="panel-head">
          <h2>Onboarding Progress</h2>
          {canSeeEmployeesPage && <Link className="btn ghost small" to="/employees">View all &rarr;</Link>}
        </div>
        <div className="panel-body flush">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Employee</th><th>Department</th><th>Progress</th><th>Status</th></tr></thead>
              <tbody>
                {employees.length === 0 && (
                  <tr><td colSpan={4}><div className="empty-state"><Icon name="inbox" /><div>No employees yet.</div></div></td></tr>
                )}
                {employees.map((e) => {
                  const pct = Math.round((e.profileCompletionPct + e.taskCompletionPct + e.approvalCompletionPct + e.accessCompletionPct) / 4);
                  return (
                    <tr key={e.employeeId} className="clickable" onClick={() => navigate(`/employees/${e.employeeId}`)}>
                      <td><div className="employee-cell"><Avatar name={e.fullName} /><strong>{e.fullName}</strong></div></td>
                      <td>{e.department}</td>
                      <td>
                        <div className="progress-row">
                          <div className="progress"><span style={{ width: pct + '%' }} /></div>
                          <span className="pct">{pct}%</span>
                        </div>
                      </td>
                      <td><span className={'pill ' + statusPillClass(e.status)}>{e.status}</span></td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      {showSecondaryRow && (
        <div style={{ display: 'grid', gridTemplateColumns: canSeeActivityFeed && canSeeAccessQueue ? '1.3fr 1fr' : '1fr', gap: '1.2rem' }}>
          {canSeeActivityFeed && (
            <div className="panel">
              <div className="panel-head"><h2>Recent Activity</h2></div>
              <div className="panel-body">
                <ul className="feed">
                  {activity.length === 0 && <li><div className="empty-state"><Icon name="inbox" /><div>No activity yet.</div></div></li>}
                  {activity.map((e) => (
                    <li key={e._id}>
                      <span className="f-dot" />
                      <span className="f-text">{e.action.replaceAll('_', ' ').toLowerCase()} &middot; {e.actorRole}</span>
                      <span className="f-time">{timeAgo(e.timestamp)}</span>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          )}
          {canSeeAccessQueue && (
            <div className="panel">
              <div className="panel-head"><h2>Access Provisioning</h2></div>
              <div className="panel-body">
                <ul className="task-list">
                  {pendingAccess.length === 0 && <li><div className="empty-state"><Icon name="inbox" /><div>Nothing pending.</div></div></li>}
                  {pendingAccess.map((a) => (
                    <li className="task-row" key={a.accessId}>
                      <span className="t-icon"><Icon name="key" /></span>
                      <div className="t-body"><div className="t-name">{a.itemName} &mdash; {a.employeeName}</div></div>
                      <div className="t-actions"><span className="pill warn">Pending</span></div>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

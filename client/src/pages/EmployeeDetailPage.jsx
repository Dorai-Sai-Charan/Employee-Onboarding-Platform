import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../api/AuthContext';
import { useToast } from '../components/ToastContext';
import { statusPillClass } from '../components/StatCard';
import Icon from '../components/Icon';

export default function EmployeeDetailPage() {
  const { id } = useParams();
  const auth = useAuth();
  const showToast = useToast();
  const role = auth.user.role;
  const canAddTasks = role === 'HR_ADMIN';
  const canSeeEmployeesList = role === 'HR_ADMIN' || role === 'IT' || role === 'MANAGER';
  const [employee, setEmployee] = useState(null);
  const [tasks, setTasks] = useState([]);
  const [newTaskName, setNewTaskName] = useState('');
  const [loadError, setLoadError] = useState(false);

  async function load() {
    setLoadError(false);
    try {
      const [empRes, taskRes] = await Promise.all([
        auth.client.get(`/employees/${id}`),
        auth.client.get(`/employees/${id}/tasks`),
      ]);
      setEmployee(empRes.data);
      setTasks(taskRes.data);
    } catch {
      setLoadError(true);
    }
  }

  useEffect(() => { load(); /* eslint-disable-next-line react-hooks/exhaustive-deps */ }, [id]);

  async function addTask(e) {
    e.preventDefault();
    if (!newTaskName.trim()) return;
    try {
      await auth.client.post(`/employees/${id}/tasks`, { taskName: newTaskName, ownerRole: 'NEW_HIRE' });
      setNewTaskName('');
      showToast('Task added');
      await load();
    } catch (err) {
      showToast(err.response?.data?.error || 'Failed to add task');
    }
  }

  function canToggle(task) {
    return role === 'HR_ADMIN' || task.ownerRole === role;
  }

  async function toggleTask(task) {
    if (!canToggle(task)) {
      showToast(`Only ${task.ownerRole.replace('_', ' ')} or HR Admin can update this task`);
      return;
    }
    try {
      const next = task.status === 'PENDING' ? 'IN_PROGRESS' : task.status === 'IN_PROGRESS' ? 'COMPLETED' : 'PENDING';
      await auth.client.patch(`/tasks/${task.taskId}/status`, { status: next });
      await load();
    } catch (err) {
      showToast(err.response?.data?.error || 'Failed to update task');
    }
  }

  if (loadError) {
    return (
      <div className="content">
        <div className="empty-state"><Icon name="alert" /><div>You don't have access to this record.</div></div>
      </div>
    );
  }

  if (!employee) {
    return <div className="content"><p className="empty-state">Loading...</p></div>;
  }

  const overallPct = Math.round((employee.profileCompletionPct + employee.taskCompletionPct + employee.approvalCompletionPct + employee.accessCompletionPct) / 4);

  return (
    <div className="content">
      {canSeeEmployeesList && (
        <Link className="btn ghost small" to="/employees" style={{ marginBottom: '1rem', display: 'inline-flex' }}>
          <Icon name="chevronLeft" />All employees
        </Link>
      )}

      <div className="topbar">
        <div>
          <h1>{employee.fullName}</h1>
          <div className="sub">{employee.department} &middot; {employee.email}</div>
        </div>
        <span className={'pill ' + statusPillClass(employee.status)}>{employee.status}</span>
      </div>

      <div className="stat-grid">
        <div className="stat-card"><div className="label">Profile</div><div className="value">{employee.profileCompletionPct}%</div></div>
        <div className="stat-card"><div className="label">Tasks</div><div className="value">{employee.taskCompletionPct}%</div></div>
        <div className="stat-card"><div className="label">Approvals</div><div className="value">{employee.approvalCompletionPct}%</div></div>
        <div className="stat-card"><div className="label">Access</div><div className="value">{employee.accessCompletionPct}%</div></div>
      </div>

      <div className="panel">
        <div className="panel-head">
          <h2>Tasks</h2>
          <div className="sub" style={{ margin: 0 }}>{overallPct}% overall ready</div>
        </div>
        <div className="panel-body">
          {canAddTasks && (
            <form onSubmit={addTask} style={{ display: 'flex', gap: '0.6rem', marginBottom: '1.1rem' }}>
              <input placeholder="Add a task (e.g. Submit ID proof)" value={newTaskName} onChange={(e) => setNewTaskName(e.target.value)} />
              <button className="btn primary small" type="submit"><Icon name="plus" />Add</button>
            </form>
          )}
          <ul className="task-list">
            {tasks.length === 0 && <li><div className="empty-state"><Icon name="inbox" /><div>No tasks yet.</div></div></li>}
            {tasks.map((t) => (
              <li className={'task-row' + (t.status === 'COMPLETED' ? ' state-complete' : '')} key={t.taskId}>
                <span
                  className="t-icon"
                  style={canToggle(t) ? undefined : { cursor: 'default', opacity: 0.6 }}
                  onClick={() => toggleTask(t)}
                >
                  {t.status === 'COMPLETED' && <Icon name="check" />}
                </span>
                <div className="t-body">
                  <div className="t-name">{t.taskName}</div>
                  <div className="t-meta">Owned by {t.ownerRole.replace('_', ' ')}</div>
                </div>
                <div className="t-actions"><span className={'pill ' + statusPillClass(t.status)}>{t.status}</span></div>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </div>
  );
}

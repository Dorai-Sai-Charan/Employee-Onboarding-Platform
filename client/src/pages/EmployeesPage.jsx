import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../api/AuthContext';
import { useToast } from '../components/ToastContext';
import { statusPillClass } from '../components/StatCard';
import Icon, { Avatar } from '../components/Icon';
import Modal from '../components/Modal';

const EMPTY_FORM = { fullName: '', email: '', department: '', managerUserId: '' };

export default function EmployeesPage() {
  const auth = useAuth();
  const showToast = useToast();
  const navigate = useNavigate();
  const role = auth.user.role;
  const canCreate = role === 'HR_ADMIN';
  const heading = role === 'MANAGER' ? 'My Team' : 'Employees';
  const subheading = role === 'MANAGER'
    ? 'Your direct reports and their onboarding progress.'
    : 'One onboarding case per employee, with a manager and checklist attached.';

  const [employees, setEmployees] = useState([]);
  const [managers, setManagers] = useState([]);
  const [modalOpen, setModalOpen] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function load() {
    const endpoint = role === 'MANAGER' ? '/employees/managed' : '/employees';
    const { data } = await auth.client.get(endpoint);
    setEmployees(data);
  }

  useEffect(() => { load(); /* eslint-disable-next-line react-hooks/exhaustive-deps */ }, [role]);

  async function openCreateModal() {
    setError('');
    setForm(EMPTY_FORM);
    setModalOpen(true);
    try {
      const { data } = await auth.client.get('/users', { params: { role: 'MANAGER' } });
      setManagers(data);
    } catch (err) {
      setManagers([]);
      showToast(err.response?.data?.error || 'Failed to load managers');
    }
  }

  async function handleCreate(e) {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await auth.client.post('/employees', { ...form, managerUserId: Number(form.managerUserId) });
      setModalOpen(false);
      setForm(EMPTY_FORM);
      showToast('Onboarding case created for ' + form.fullName);
      await load();
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to create employee');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="content">
      <div className="topbar">
        <div>
          <h1>{heading}</h1>
          <div className="sub">{subheading}</div>
        </div>
        {canCreate && (
          <button className="btn primary" onClick={openCreateModal}><Icon name="plus" />New Employee</button>
        )}
      </div>

      <div className="panel">
        <div className="panel-body flush">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Employee</th><th>Department</th><th>Profile</th><th>Tasks</th><th>Status</th></tr></thead>
              <tbody>
                {employees.length === 0 && (
                  <tr><td colSpan={5}><div className="empty-state"><Icon name="inbox" /><div>No employees yet.</div></div></td></tr>
                )}
                {employees.map((e) => (
                  <tr key={e.employeeId} className="clickable" onClick={() => navigate(`/employees/${e.employeeId}`)}>
                    <td><div className="employee-cell"><Avatar name={e.fullName} /><strong>{e.fullName}</strong></div></td>
                    <td>{e.department}</td>
                    <td>{e.profileCompletionPct}%</td>
                    <td>{e.taskCompletionPct}%</td>
                    <td><span className={'pill ' + statusPillClass(e.status)}>{e.status}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      {modalOpen && (
        <Modal title="New Employee" onClose={() => setModalOpen(false)}>
          <form onSubmit={handleCreate}>
            <div className="field">
              <label htmlFor="fullName">Full name</label>
              <input id="fullName" value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} required />
            </div>
            <div className="field">
              <label htmlFor="email">Email</label>
              <input id="email" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required />
            </div>
            <div className="field">
              <label htmlFor="department">Department</label>
              <input id="department" value={form.department} onChange={(e) => setForm({ ...form, department: e.target.value })} required />
            </div>
            <div className="field">
              <label htmlFor="managerUserId">Manager</label>
              <select id="managerUserId" value={form.managerUserId} onChange={(e) => setForm({ ...form, managerUserId: e.target.value })} required>
                <option value="">Select a manager...</option>
                {managers.map((m) => <option key={m.userId} value={m.userId}>{m.email}</option>)}
              </select>
              <div className="hint">Login credentials are emailed automatically once the case is created.</div>
            </div>
            {error && <div className="field has-error"><div className="error" style={{ display: 'block' }}>{error}</div></div>}
            <div className="modal-actions">
              <button type="button" className="btn ghost" onClick={() => setModalOpen(false)}>Cancel</button>
              <button type="submit" className="btn primary" disabled={submitting}>{submitting ? 'Creating...' : 'Create case'}</button>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}

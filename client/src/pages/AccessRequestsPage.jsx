import { useEffect, useState } from 'react';
import { useAuth } from '../api/AuthContext';
import { useToast } from '../components/ToastContext';
import StatCard from '../components/StatCard';
import Icon from '../components/Icon';

export default function AccessRequestsPage() {
  const auth = useAuth();
  const showToast = useToast();
  const role = auth.user.role;
  const canCreate = role === 'HR_ADMIN';
  const canGrant = role === 'IT';
  const [items, setItems] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [newForm, setNewForm] = useState({ employeeId: '', itemName: '' });

  async function load() {
    const { data } = await auth.client.get('/access-requests');
    setItems(data);
    if (canCreate) {
      const { data: employeesData } = await auth.client.get('/employees');
      setEmployees(employeesData);
    }
  }

  useEffect(() => { load(); /* eslint-disable-next-line react-hooks/exhaustive-deps */ }, [role]);

  async function addRequest(e) {
    e.preventDefault();
    if (!newForm.employeeId || !newForm.itemName.trim()) {
      showToast('Select an employee and enter a system/equipment name first');
      return;
    }
    try {
      await auth.client.post(`/employees/${newForm.employeeId}/access-requests`, { itemName: newForm.itemName });
      setNewForm({ employeeId: '', itemName: '' });
      showToast('Access request logged');
      await load();
    } catch (err) {
      showToast(err.response?.data?.error || 'Failed to log request');
    }
  }

  async function grant(item) {
    try {
      await auth.client.patch(`/access-requests/${item.accessId}/grant`);
      showToast('Granted: ' + item.itemName + ' for ' + item.employeeName);
      await load();
    } catch (err) {
      showToast(err.response?.data?.error || 'Failed to grant');
    }
  }

  const pendingCount = items.filter((i) => i.status === 'PENDING').length;
  const grantedCount = items.filter((i) => i.status === 'GRANTED').length;

  return (
    <div className="content">
      <div className="topbar">
        <div>
          <h1>Access Requests</h1>
          <div className="sub">Every provisioning request is logged so nothing gets lost.</div>
        </div>
      </div>

      <div className="stat-grid">
        <StatCard label="Pending" value={pendingCount} icon="key" tone="accent" />
        <StatCard label="Granted" value={grantedCount} icon="checkSquare" />
        <StatCard label="Total Requests" value={items.length} icon="grid" />
      </div>

      {canCreate && (
        <div className="panel">
          <div className="panel-head"><h2>Log a request</h2></div>
          <div className="panel-body">
            <form onSubmit={addRequest} style={{ display: 'flex', gap: '0.6rem', alignItems: 'flex-end' }}>
              <div className="field" style={{ flex: 1, marginBottom: 0 }}>
                <label htmlFor="access-employee">Employee</label>
                <select id="access-employee" value={newForm.employeeId} onChange={(e) => setNewForm({ ...newForm, employeeId: e.target.value })}>
                  <option value="">Select an employee...</option>
                  {employees.map((e) => <option key={e.employeeId} value={e.employeeId}>{e.fullName}</option>)}
                </select>
              </div>
              <div className="field" style={{ flex: 1, marginBottom: 0 }}>
                <label htmlFor="access-item">System / equipment</label>
                <input id="access-item" placeholder="e.g. Laptop, Email account, VPN" value={newForm.itemName} onChange={(e) => setNewForm({ ...newForm, itemName: e.target.value })} />
              </div>
              <button className="btn primary" type="submit"><Icon name="plus" />Log request</button>
            </form>
          </div>
        </div>
      )}

      <div className="panel">
        <div className="panel-head"><h2>Requests</h2></div>
        <div className="panel-body flush">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Employee</th><th>System</th><th>Status</th>{canGrant && <th></th>}</tr></thead>
              <tbody>
                {items.length === 0 && <tr><td colSpan={canGrant ? 4 : 3}><div className="empty-state"><Icon name="inbox" /><div>Nothing logged yet.</div></div></td></tr>}
                {items.map((item) => (
                  <tr key={item.accessId}>
                    <td>{item.employeeName}</td>
                    <td>{item.itemName}</td>
                    <td><span className={'pill ' + (item.status === 'GRANTED' ? 'good' : 'warn')}>{item.status}</span></td>
                    {canGrant && (
                      <td>{item.status === 'PENDING' && <button className="btn success small" onClick={() => grant(item)}><Icon name="check" />Grant</button>}</td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  );
}

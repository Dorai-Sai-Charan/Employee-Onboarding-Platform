import { useEffect, useState } from 'react';
import { useAuth } from '../api/AuthContext';
import { useToast } from '../components/ToastContext';
import Icon from '../components/Icon';
import Modal from '../components/Modal';

export default function ApprovalsPage() {
  const auth = useAuth();
  const showToast = useToast();
  const role = auth.user.role;
  const canCreate = role === 'HR_ADMIN';
  const canDecide = role === 'MANAGER';
  const [approvals, setApprovals] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [newForm, setNewForm] = useState({ employeeId: '', title: '' });
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectReason, setRejectReason] = useState('');

  async function load() {
    const { data } = await auth.client.get('/approvals');
    setApprovals(data);
    if (canCreate) {
      const { data: employeesData } = await auth.client.get('/employees');
      setEmployees(employeesData);
    }
  }

  useEffect(() => { load(); /* eslint-disable-next-line react-hooks/exhaustive-deps */ }, [role]);

  async function addApproval(e) {
    e.preventDefault();
    if (!newForm.employeeId || !newForm.title.trim()) {
      showToast('Select an employee and enter a title first');
      return;
    }
    try {
      await auth.client.post(`/employees/${newForm.employeeId}/approvals`, { title: newForm.title });
      setNewForm({ employeeId: '', title: '' });
      showToast('Approval requested');
      await load();
    } catch (err) {
      showToast(err.response?.data?.error || 'Failed to request approval');
    }
  }

  async function approve(item) {
    try {
      await auth.client.patch(`/approvals/${item.approvalId}/decision`, { status: 'APPROVED' });
      showToast('Approved: ' + item.title);
      await load();
    } catch (err) {
      showToast(err.response?.data?.error || 'Failed to approve');
    }
  }

  async function submitReject(e) {
    e.preventDefault();
    try {
      await auth.client.patch(`/approvals/${rejectTarget.approvalId}/decision`, { status: 'REJECTED', comment: rejectReason });
      setRejectTarget(null);
      setRejectReason('');
      showToast('Rejected: ' + rejectTarget.title);
      await load();
    } catch (err) {
      showToast(err.response?.data?.error || 'Failed to reject');
    }
  }

  const pending = approvals.filter((a) => a.status === 'PENDING');
  const decided = approvals.filter((a) => a.status !== 'PENDING');

  return (
    <div className="content">
      <div className="topbar">
        <div>
          <h1>Approvals</h1>
          <div className="sub">Every onboarding approval needs an explicit manager decision.</div>
        </div>
      </div>

      {canCreate && (
        <div className="panel">
          <div className="panel-head"><h2>Request an approval</h2></div>
          <div className="panel-body">
            <form onSubmit={addApproval} style={{ display: 'flex', gap: '0.6rem', alignItems: 'flex-end' }}>
              <div className="field" style={{ flex: 1, marginBottom: 0 }}>
                <label htmlFor="approval-employee">Employee</label>
                <select id="approval-employee" value={newForm.employeeId} onChange={(e) => setNewForm({ ...newForm, employeeId: e.target.value })}>
                  <option value="">Select an employee...</option>
                  {employees.map((e) => <option key={e.employeeId} value={e.employeeId}>{e.fullName}</option>)}
                </select>
              </div>
              <div className="field" style={{ flex: 1, marginBottom: 0 }}>
                <label htmlFor="approval-title">Title</label>
                <input id="approval-title" placeholder="e.g. Equipment approval" value={newForm.title} onChange={(e) => setNewForm({ ...newForm, title: e.target.value })} />
              </div>
              <button className="btn primary" type="submit"><Icon name="plus" />Request</button>
            </form>
          </div>
        </div>
      )}

      <div className="panel">
        <div className="panel-head"><h2>Pending Decision</h2></div>
        <div className="panel-body flush">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Employee</th><th>Title</th>{canDecide && <th></th>}</tr></thead>
              <tbody>
                {pending.length === 0 && <tr><td colSpan={canDecide ? 3 : 2}><div className="empty-state"><Icon name="inbox" /><div>Nothing pending.</div></div></td></tr>}
                {pending.map((a) => (
                  <tr key={a.approvalId}>
                    <td>{a.employeeName}</td>
                    <td>{a.title}</td>
                    {canDecide && (
                      <td style={{ display: 'flex', gap: '0.4rem' }}>
                        <button className="btn success small" onClick={() => approve(a)}><Icon name="check" />Approve</button>
                        <button className="btn danger-line small" onClick={() => setRejectTarget(a)}><Icon name="x" />Reject</button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <div className="panel">
        <div className="panel-head"><h2>Decision History</h2></div>
        <div className="panel-body flush">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Employee</th><th>Title</th><th>Decision</th><th>Reason</th></tr></thead>
              <tbody>
                {decided.length === 0 && <tr><td colSpan={4}><div className="empty-state"><Icon name="inbox" /><div>No decisions yet.</div></div></td></tr>}
                {decided.map((a) => (
                  <tr key={a.approvalId}>
                    <td>{a.employeeName}</td>
                    <td>{a.title}</td>
                    <td><span className={'pill ' + (a.status === 'APPROVED' ? 'good' : 'bad')}>{a.status}</span></td>
                    <td>{a.comment || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      {rejectTarget && (
        <Modal title="Reject approval" onClose={() => setRejectTarget(null)}>
          <form onSubmit={submitReject}>
            <div className="field">
              <label htmlFor="reject-reason">Reason</label>
              <textarea id="reject-reason" rows={3} placeholder="Why is this being rejected?" value={rejectReason} onChange={(e) => setRejectReason(e.target.value)} />
            </div>
            <div className="modal-actions">
              <button type="button" className="btn ghost" onClick={() => setRejectTarget(null)}>Cancel</button>
              <button type="submit" className="btn primary">Reject</button>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}

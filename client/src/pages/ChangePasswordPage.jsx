import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../api/AuthContext';
import { useToast } from '../components/ToastContext';
import Icon from '../components/Icon';

const EMPTY_FORM = { currentPassword: '', newPassword: '', confirmPassword: '' };

export default function ChangePasswordPage({ forced = false }) {
  const auth = useAuth();
  const navigate = useNavigate();
  const showToast = useToast();
  const [form, setForm] = useState(EMPTY_FORM);
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');

    if (form.newPassword !== form.confirmPassword) {
      setError('New passwords do not match');
      return;
    }

    setSubmitting(true);
    try {
      await auth.changePassword(form.currentPassword, form.newPassword);
      showToast('Password updated');
      if (!forced) navigate('/');
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to change password');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="auth-shell">
      <div className="auth-card">
        <div className="brand">
          <div className="mark">EO</div>
          <div className="name">OnboardPro</div>
        </div>

        {forced && (
          <div className="banner">
            <Icon name="alert" />
            <div><strong>You must change your password.</strong> This account was issued a temporary password &mdash; set your own before continuing.</div>
          </div>
        )}

        <h3 style={{ marginBottom: '1rem' }}>Change password</h3>

        <form onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="current-password">Current password</label>
            <input id="current-password" type="password" required
              value={form.currentPassword} onChange={(e) => setForm({ ...form, currentPassword: e.target.value })} />
          </div>
          <div className="field">
            <label htmlFor="new-password">New password</label>
            <input id="new-password" type="password" required minLength={8}
              value={form.newPassword} onChange={(e) => setForm({ ...form, newPassword: e.target.value })} />
          </div>
          <div className="field">
            <label htmlFor="confirm-new-password">Confirm new password</label>
            <input id="confirm-new-password" type="password" required minLength={8}
              value={form.confirmPassword} onChange={(e) => setForm({ ...form, confirmPassword: e.target.value })} />
          </div>

          {error && <div className="error">{error}</div>}

          <button className="btn primary" type="submit" style={{ width: '100%', justifyContent: 'center' }} disabled={submitting}>
            {submitting ? 'Saving...' : 'Update password'}
          </button>
        </form>

        {!forced && <div className="switch"><a onClick={() => navigate(-1)}>Cancel</a></div>}
      </div>
    </div>
  );
}

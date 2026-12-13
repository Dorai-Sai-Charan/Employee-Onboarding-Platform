import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../api/AuthContext';

const ROLE_OPTIONS = [
  { value: 'HR_ADMIN', label: 'HR Admin' },
  { value: 'MANAGER', label: 'Manager' },
  { value: 'IT', label: 'IT' },
];

const EMPTY_FORM = { email: '', password: '', confirmPassword: '', role: 'HR_ADMIN' };

export default function AuthPage() {
  const auth = useAuth();
  const navigate = useNavigate();
  const [mode, setMode] = useState('login');
  const [form, setForm] = useState(EMPTY_FORM);
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  function switchMode(next) {
    setMode(next);
    setError('');
    setForm(EMPTY_FORM);
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');

    if (mode === 'register' && form.password !== form.confirmPassword) {
      setError('Passwords do not match');
      return;
    }

    setSubmitting(true);
    try {
      if (mode === 'login') {
        await auth.login(form.email, form.password);
      } else {
        await auth.register(form.email, form.password, form.role);
      }
      navigate('/', { replace: true });
    } catch (err) {
      setError(err.response?.data?.error || 'Something went wrong. Please try again.');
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

        <div className="auth-tabs">
          <button type="button" className={mode === 'login' ? 'active' : ''} onClick={() => switchMode('login')}>Log in</button>
          <button type="button" className={mode === 'register' ? 'active' : ''} onClick={() => switchMode('register')}>Register</button>
        </div>

        <form onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="auth-email">Email</label>
            <input id="auth-email" type="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
          </div>

          <div className="field">
            <label htmlFor="auth-password">Password</label>
            <input id="auth-password" type="password" required minLength={mode === 'register' ? 8 : undefined}
              value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
          </div>

          {mode === 'register' && (
            <>
              <div className="field">
                <label htmlFor="auth-confirm">Confirm password</label>
                <input id="auth-confirm" type="password" required minLength={8}
                  value={form.confirmPassword} onChange={(e) => setForm({ ...form, confirmPassword: e.target.value })} />
              </div>
              <div className="field">
                <label htmlFor="auth-role">Role</label>
                <select id="auth-role" value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}>
                  {ROLE_OPTIONS.map((r) => <option key={r.value} value={r.value}>{r.label}</option>)}
                </select>
                <div className="hint">New hire accounts are created by HR from the Employees page, not here.</div>
              </div>
            </>
          )}

          {mode === 'login' && (
            <div className="field-link"><Link to="/forgot-password">Forgot password?</Link></div>
          )}

          {error && <div className="error">{error}</div>}

          <button className="btn primary" type="submit" style={{ width: '100%', justifyContent: 'center' }} disabled={submitting}>
            {submitting ? 'Please wait...' : mode === 'login' ? 'Log in' : 'Create account'}
          </button>
        </form>

        <div className="switch">
          {mode === 'login' ? (
            <>Don&apos;t have an account? <a onClick={() => switchMode('register')}>Register</a></>
          ) : (
            <>Already have an account? <a onClick={() => switchMode('login')}>Log in</a></>
          )}
        </div>
      </div>
    </div>
  );
}

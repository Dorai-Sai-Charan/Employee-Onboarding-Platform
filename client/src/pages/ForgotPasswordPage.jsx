import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../api/AuthContext';

export default function ForgotPasswordPage() {
  const auth = useAuth();
  const [email, setEmail] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [sent, setSent] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setSubmitting(true);
    try {
      await auth.forgotPassword(email);
    } finally {
      setSubmitting(false);
      setSent(true);
    }
  }

  return (
    <div className="auth-shell">
      <div className="auth-card">
        <div className="brand">
          <div className="mark">EO</div>
          <div className="name">OnboardPro</div>
        </div>
        <h3 style={{ marginBottom: '0.9rem' }}>Forgot password</h3>

        {sent ? (
          <>
            <p className="sub" style={{ marginBottom: '1.3rem' }}>
              If that email is registered, a new temporary password has been sent to it. Log in with it, then
              change your password from your account menu.
            </p>
            <Link className="btn primary" style={{ width: '100%', justifyContent: 'center' }} to="/auth">Back to log in</Link>
          </>
        ) : (
          <form onSubmit={handleSubmit}>
            <div className="field">
              <label htmlFor="forgot-email">Email</label>
              <input id="forgot-email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
              <div className="hint">We'll email a new temporary password to this address.</div>
            </div>
            <button className="btn primary" type="submit" style={{ width: '100%', justifyContent: 'center' }} disabled={submitting}>
              {submitting ? 'Sending...' : 'Send new password'}
            </button>
          </form>
        )}

        <div className="switch"><Link to="/auth">Back to log in</Link></div>
      </div>
    </div>
  );
}

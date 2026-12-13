import { BrowserRouter, Navigate, Routes, Route } from 'react-router-dom';
import { AuthProvider, useAuth } from './api/AuthContext';
import { ToastProvider } from './components/ToastContext';
import TopNav from './components/TopNav';
import AuthPage from './pages/AuthPage';
import ForgotPasswordPage from './pages/ForgotPasswordPage';
import ChangePasswordPage from './pages/ChangePasswordPage';
import DashboardPage from './pages/DashboardPage';
import EmployeesPage from './pages/EmployeesPage';
import EmployeeDetailPage from './pages/EmployeeDetailPage';
import ApprovalsPage from './pages/ApprovalsPage';
import AccessRequestsPage from './pages/AccessRequestsPage';

function RequireRole({ roles, children }) {
  const auth = useAuth();
  if (!roles.includes(auth.user.role)) {
    return <Navigate to="/" replace />;
  }
  return children;
}

function AppShell() {
  const auth = useAuth();

  if (auth.status === 'loading') {
    return <div className="content"><p className="empty-state">Loading...</p></div>;
  }

  if (auth.status === 'anonymous') {
    return (
      <Routes>
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="*" element={<AuthPage />} />
      </Routes>
    );
  }

  if (auth.user.mustChangePassword) {
    return (
      <Routes>
        <Route path="*" element={<ChangePasswordPage forced />} />
      </Routes>
    );
  }

  return (
    <>
      <TopNav />
      <Routes>
        <Route path="/" element={<DashboardPage />} />
        <Route path="/employees" element={
          <RequireRole roles={['HR_ADMIN', 'IT', 'MANAGER']}><EmployeesPage /></RequireRole>
        } />
        <Route path="/employees/:id" element={<EmployeeDetailPage />} />
        <Route path="/approvals" element={
          <RequireRole roles={['HR_ADMIN', 'MANAGER']}><ApprovalsPage /></RequireRole>
        } />
        <Route path="/access-requests" element={
          <RequireRole roles={['HR_ADMIN', 'IT']}><AccessRequestsPage /></RequireRole>
        } />
        <Route path="/change-password" element={<ChangePasswordPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <ToastProvider>
        <BrowserRouter>
          <AppShell />
        </BrowserRouter>
      </ToastProvider>
    </AuthProvider>
  );
}

import { useEffect, useRef, useState } from 'react';
import { NavLink, useNavigate } from 'react-router-dom';
import Icon from './Icon';
import { useAuth } from '../api/AuthContext';

const ROLE_LABELS = { HR_ADMIN: 'HR Admin', MANAGER: 'Manager', IT: 'IT', NEW_HIRE: 'New Hire' };

function linksForRole(user) {
  const links = [{ to: '/', label: 'Dashboard', icon: 'grid', end: true }];

  if (user.role === 'HR_ADMIN' || user.role === 'IT' || user.role === 'MANAGER') {
    links.push({ to: '/employees', label: user.role === 'MANAGER' ? 'My Team' : 'Employees', icon: 'briefcase' });
  }
  if (user.role === 'HR_ADMIN' || user.role === 'MANAGER') {
    links.push({ to: '/approvals', label: 'Approvals', icon: 'checkSquare' });
  }
  if (user.role === 'HR_ADMIN' || user.role === 'IT') {
    links.push({ to: '/access-requests', label: 'Access Requests', icon: 'key' });
  }
  if (user.role === 'NEW_HIRE' && user.employeeId) {
    links.push({ to: `/employees/${user.employeeId}`, label: 'My Profile', icon: 'user', end: true });
  }

  return links;
}

export default function TopNav() {
  const auth = useAuth();
  const navigate = useNavigate();
  const [pendingApprovals, setPendingApprovals] = useState(0);
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef(null);

  useEffect(() => {
    auth.client.get('/dashboard/summary').then(({ data }) => {
      setPendingApprovals(data.pendingApprovalCount || 0);
    }).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [auth.user.userId]);

  useEffect(() => {
    if (!menuOpen) return;
    function handleClickOutside(e) {
      if (menuRef.current && !menuRef.current.contains(e.target)) {
        setMenuOpen(false);
      }
    }
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, [menuOpen]);

  const links = linksForRole(auth.user);

  function handleChangePassword() {
    setMenuOpen(false);
    navigate('/change-password');
  }

  function handleLogout() {
    setMenuOpen(false);
    auth.logout();
    navigate('/auth', { replace: true });
  }

  return (
    <header className="topnav">
      <div className="topnav-inner">
        <div className="brand">
          <div className="mark">EO</div>
          <div className="name">OnboardPro</div>
        </div>
        <nav className="nav-links">
          {links.map((link) => (
            <NavLink key={link.to} to={link.to} end={link.end} className={({ isActive }) => 'nav-link' + (isActive ? ' active' : '')}>
              <Icon name={link.icon} />
              <span>{link.label}</span>
              {link.to === '/approvals' && pendingApprovals > 0 && <span className="count">{pendingApprovals}</span>}
            </NavLink>
          ))}
        </nav>
        <div className="user-menu" ref={menuRef}>
          <button className="user-menu-trigger" onClick={() => setMenuOpen((v) => !v)}>
            <span className="avatar">{auth.user.email[0].toUpperCase()}</span>
            <span className="user-menu-role">{ROLE_LABELS[auth.user.role]}</span>
          </button>
          {menuOpen && (
            <div className="user-menu-dropdown">
              <div className="user-menu-email">{auth.user.email}</div>
              <button className="user-menu-item" onClick={handleChangePassword}>
                <Icon name="lock" />Change password
              </button>
              <button className="user-menu-item" onClick={handleLogout}>
                <Icon name="logout" />Log out
              </button>
            </div>
          )}
        </div>
      </div>
    </header>
  );
}

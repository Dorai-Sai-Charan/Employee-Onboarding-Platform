const ICON_PATHS = {
  grid: <><rect x="3" y="3" width="7" height="7" rx="1.5" /><rect x="14" y="3" width="7" height="7" rx="1.5" /><rect x="3" y="14" width="7" height="7" rx="1.5" /><rect x="14" y="14" width="7" height="7" rx="1.5" /></>,
  briefcase: <><rect x="2" y="7" width="20" height="13" rx="2" /><path d="M8 7V5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2" /><line x1="2" y1="12" x2="22" y2="12" /></>,
  checkSquare: <><rect x="3" y="3" width="18" height="18" rx="2" /><polyline points="7 12 10.5 15.5 17 8.5" /></>,
  key: <><circle cx="7.2" cy="16.8" r="3.3" /><line x1="9.5" y1="14.5" x2="20" y2="4" /><line x1="15" y1="9" x2="18" y2="6" /><line x1="17.3" y1="6.7" x2="19.3" y2="4.7" /></>,
  user: <><circle cx="12" cy="8" r="3.3" /><path d="M5 20c0-3.5 3.2-6 7-6s7 2.5 7 6" /></>,
  check: <polyline points="5 12 10 17 19 6" />,
  plus: <><line x1="12" y1="5" x2="12" y2="19" /><line x1="5" y1="12" x2="19" y2="12" /></>,
  chevronLeft: <polyline points="15 18 9 12 15 6" />,
  inbox: <><path d="M4 12h4l2 3h4l2-3h4" fill="none" /><path d="M5 6h14l3 6v8a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1v-8Z" /></>,
  alert: <><path d="M12 3 22 20H2Z" /><line x1="12" y1="9.5" x2="12" y2="14" /><circle cx="12" cy="16.8" r="0.9" fill="currentColor" stroke="none" /></>,
  calendar: <><rect x="3" y="5" width="18" height="16" rx="2" /><line x1="3" y1="10" x2="21" y2="10" /><line x1="8" y1="3" x2="8" y2="7" /><line x1="16" y1="3" x2="16" y2="7" /></>,
  x: <><line x1="6" y1="6" x2="18" y2="18" /><line x1="18" y1="6" x2="6" y2="18" /></>,
  lock: <><rect x="5" y="11" width="14" height="9" rx="2" /><path d="M8 11V7a4 4 0 0 1 8 0v4" /></>,
  logout: <><path d="M14 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4" /><polyline points="10 17 15 12 10 7" /><line x1="15" y1="12" x2="3" y2="12" /></>,
};

export default function Icon({ name, className }) {
  return (
    <svg
      className={"icon" + (className ? " " + className : "")}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      {ICON_PATHS[name] || null}
    </svg>
  );
}

export function initials(name) {
  const parts = String(name || '').trim().split(/\s+/);
  return ((parts[0] || '')[0] || '').toUpperCase() + ((parts[1] || '')[0] || '').toUpperCase();
}

export function Avatar({ name }) {
  return <span className="avatar">{initials(name)}</span>;
}

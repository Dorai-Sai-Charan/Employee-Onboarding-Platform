import Icon from './Icon';

export default function StatCard({ label, value, icon, tone, suffix }) {
  return (
    <div className="stat-card">
      <div className="stat-head">
        <span className={'stat-icon' + (tone ? ' tone-' + tone : '')}>
          <Icon name={icon} />
        </span>
        <span className="label">{label}</span>
      </div>
      <div className="value">{value}{suffix || ''}</div>
    </div>
  );
}

export function statusPillClass(status) {
  if (status === 'COMPLETED' || status === 'APPROVED' || status === 'GRANTED') return 'good';
  if (status === 'IN_PROGRESS') return 'info';
  if (status === 'PENDING') return 'warn';
  if (status === 'REJECTED') return 'bad';
  return 'neutral';
}

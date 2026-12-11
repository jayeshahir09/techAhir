export function ConnectionBadge({ status }) {
  const labelMap = {
    connected: 'Connected',
    reconnecting: 'Reconnecting...',
    offline: 'Offline',
    disconnected: 'Disconnected'
  };

  return (
    <span className={`connection-badge status-${status}`} role="status" aria-live="polite">
      <span className="connection-dot" aria-hidden="true" />
      <span>{labelMap[status] || 'Offline'}</span>
    </span>
  );
}

import { Link } from 'react-router-dom';
import { ConnectionBadge } from './ConnectionBadge';

export function Navbar({ connectionStatus = null, subtitle = '9 PM Live Show' }) {
  return (
    <header className="app-navbar">
      <div className="app-navbar-inner">
        <Link to="/" className="brand-link" aria-label="PulseQuiz Live Home">
          <span className="brand-mark" aria-hidden="true">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
              <polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2" />
            </svg>
          </span>
          <span className="brand-name">PulseQuiz</span>
          <span className="brand-tag">LIVE</span>
        </Link>

        <div className="navbar-right">
          {connectionStatus ? (
            <ConnectionBadge status={connectionStatus} />
          ) : (
            <span className="schedule-pill">
              <span className="schedule-dot" aria-hidden="true" />
              <span>{subtitle}</span>
            </span>
          )}
        </div>
      </div>
    </header>
  );
}

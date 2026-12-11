import { useEffect, useState } from 'react';

export function CountdownTimer({ deadlineAt, durationMs, getRemainingMs, isOpen }) {
  const [remainingMs, setRemainingMs] = useState(() =>
    isOpen && deadlineAt ? getRemainingMs(deadlineAt) : 0
  );

  useEffect(() => {
    if (!isOpen || !deadlineAt) {
      setRemainingMs(0);
      return undefined;
    }

    setRemainingMs(getRemainingMs(deadlineAt));
    const timer = setInterval(() => {
      setRemainingMs(getRemainingMs(deadlineAt));
    }, 50);

    return () => clearInterval(timer);
  }, [isOpen, deadlineAt, getRemainingMs]);

  const safeDuration = Math.max(1, durationMs || 10000);
  const ratio = isOpen ? Math.max(0, Math.min(1, remainingMs / safeDuration)) : 0;
  const pct = ratio * 100;
  const secondsText = (remainingMs / 1000).toFixed(1);
  const urgencyClass = !isOpen || remainingMs === 0
    ? 'timer-expired'
    : remainingMs <= 2000
      ? 'timer-danger'
      : remainingMs <= 4500
        ? 'timer-warn'
        : 'timer-ok';

  const radius = 14;
  const circumference = 2 * Math.PI * radius;
  const dashOffset = circumference * (1 - ratio);

  return (
    <div className={`countdown-wrapper ${urgencyClass}`} role="timer" aria-label="Question countdown timer">
      <div className="countdown-header">
        <span className="countdown-label" aria-live="polite">
          {isOpen ? (remainingMs > 0 ? 'Time Remaining' : "Time's Up!") : 'Question Closed'}
        </span>

        <div className="countdown-clock-group">
          <svg className="countdown-ring" width="34" height="34" viewBox="0 0 36 36" aria-hidden="true">
            <circle className="countdown-ring-bg" cx="18" cy="18" r={radius} />
            <circle
              className="countdown-ring-fg"
              cx="18"
              cy="18"
              r={radius}
              strokeDasharray={circumference}
              strokeDashoffset={dashOffset}
            />
          </svg>
          <span className="countdown-value">{isOpen ? `${secondsText}s` : '0.0s'}</span>
        </div>
      </div>

      <div className="countdown-track">
        <div className="countdown-bar" style={{ width: `${pct}%` }} />
      </div>
    </div>
  );
}

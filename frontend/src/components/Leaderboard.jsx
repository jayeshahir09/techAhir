export function Leaderboard({ entries, currentPlayerId, title = 'Top 10 Leaderboard' }) {
  const medalForRank = (rank) => {
    if (rank === 1) return '🥇';
    if (rank === 2) return '🥈';
    if (rank === 3) return '🥉';
    return `#${rank}`;
  };

  const maxScore = entries?.length ? Math.max(1, entries[0].score || 0) : 1;

  return (
    <section className="card leaderboard-card">
      <div className="card-header-row">
        <h3>{title}</h3>
        <span className="muted-text">{entries?.length || 0} shown</span>
      </div>

      {!entries || entries.length === 0 ? (
        <p className="muted-text">No scores recorded yet.</p>
      ) : (
        <ol className="leaderboard-list">
          {entries.map((entry) => {
            const isMe = currentPlayerId && entry.playerId === currentPlayerId;
            const fillPct = entry.score > 0 ? Math.max(8, Math.round((entry.score / maxScore) * 100)) : 0;
            return (
              <li
                key={entry.playerId}
                className={`leaderboard-row ${isMe ? 'leaderboard-row-me' : ''}`}
              >
                {fillPct > 0 && (
                  <span
                    className="leaderboard-fill"
                    style={{ width: `${fillPct}%` }}
                    aria-hidden="true"
                  />
                )}
                <span className="lb-rank">{medalForRank(entry.rank)}</span>
                <span className="lb-name">
                  {entry.nickname}
                  {isMe && <span className="you-tag">You</span>}
                </span>
                <span className="lb-score">{entry.score.toLocaleString()} pts</span>
              </li>
            );
          })}
        </ol>
      )}
    </section>
  );
}

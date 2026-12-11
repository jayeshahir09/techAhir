import { Link } from 'react-router-dom';
import { Leaderboard } from '../components/Leaderboard';
import { Navbar } from '../components/Navbar';

export function Results({ snapshot, currentPlayerId, isHost = false, connectionStatus = null }) {
  const top = snapshot?.topLeaderboard || [];
  const first = top[0];
  const second = top[1];
  const third = top[2];

  const handleLeave = () => {
    if (snapshot?.gameId) {
      localStorage.removeItem(`quiz_player_${snapshot.gameId}`);
    }
    localStorage.removeItem('quiz_active_session');
  };

  return (
    <>
      <Navbar connectionStatus={connectionStatus} />
      <main className="page-container page-container-narrow">
        <header className="hero-header">
          <span className="page-eyebrow">FINAL STANDINGS</span>
          <h1>{snapshot?.title || 'Quiz Complete'}</h1>
          <p className="hero-subtitle">
            {snapshot?.playerCount || 0} players competed across {snapshot?.totalQuestions || 0} questions
          </p>
        </header>

        {!isHost && snapshot?.myRank != null && (
          <section className="card my-final-card">
            <span className="stat-label">YOUR FINAL RESULT</span>
            <div className="final-stats-row">
              <strong>Rank #{snapshot.myRank}</strong>
              <span>{(snapshot.myScore ?? 0).toLocaleString()} pts</span>
            </div>
          </section>
        )}

        {top.length > 0 && (
          <section className="card podium-card">
            <h2 className="podium-title">Winners Podium</h2>
            <div className="podium-grid">
              <div className="podium-spot podium-second">
                <span className="medal-chip medal-2">2</span>
                <div className="podium-name">{second ? second.nickname : '—'}</div>
                <div className="podium-score">{second ? `${second.score.toLocaleString()} pts` : ''}</div>
                <div className="podium-block block-2">2nd</div>
              </div>

              <div className="podium-spot podium-first">
                <span className="medal-chip medal-1">1</span>
                <div className="podium-name">{first ? first.nickname : '—'}</div>
                <div className="podium-score">{first ? `${first.score.toLocaleString()} pts` : ''}</div>
                <div className="podium-block block-1">1st</div>
              </div>

              <div className="podium-spot podium-third">
                <span className="medal-chip medal-3">3</span>
                <div className="podium-name">{third ? third.nickname : '—'}</div>
                <div className="podium-score">{third ? `${third.score.toLocaleString()} pts` : ''}</div>
                <div className="podium-block block-3">3rd</div>
              </div>
            </div>
          </section>
        )}

        <Leaderboard
          entries={top}
          currentPlayerId={currentPlayerId}
          title="Final Top 10 Standings"
        />

        <div className="center-actions">
          <Link to="/" className="btn btn-primary btn-lg" onClick={handleLeave}>
            Back to Home
          </Link>
        </div>
      </main>
    </>
  );
}

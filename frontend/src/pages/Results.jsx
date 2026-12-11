import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { quizApi } from '../api/client';
import { Leaderboard } from '../components/Leaderboard';
import { Navbar } from '../components/Navbar';

export function Results({ snapshot: propSnapshot = null, currentPlayerId, isHost = false, connectionStatus = null }) {
  const { gameId } = useParams();
  const [loadedSnapshot, setLoadedSnapshot] = useState(propSnapshot);
  const [loading, setLoading] = useState(!propSnapshot && Boolean(gameId));
  const [loadError, setLoadError] = useState('');
  const [shared, setShared] = useState(false);

  useEffect(() => {
    if (propSnapshot) {
      setLoadedSnapshot(propSnapshot);
      setLoading(false);
      return undefined;
    }
    if (!gameId) {
      return undefined;
    }

    let cancelled = false;
    setLoading(true);
    quizApi.getGameState(gameId)
      .then((data) => {
        if (!cancelled) {
          setLoadedSnapshot(data);
          setLoadError('');
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setLoadError(err.message || 'Unable to load final results.');
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [propSnapshot, gameId]);

  const snapshot = propSnapshot || loadedSnapshot;

  const handleLeave = () => {
    if (snapshot?.gameId) {
      localStorage.removeItem(`quiz_player_${snapshot.gameId}`);
    }
    localStorage.removeItem('quiz_active_session');
  };

  const handleShare = async () => {
    if (!snapshot) return;
    const text = `I finished #${snapshot.myRank} with ${(snapshot.myScore ?? 0).toLocaleString()} pts in "${snapshot.title}" on PulseQuiz Live!`;
    try {
      await navigator.clipboard.writeText(text);
      setShared(true);
      setTimeout(() => setShared(false), 2000);
    } catch {
      // ignore clipboard restrictions
    }
  };

  if (loading) {
    return (
      <>
        <Navbar connectionStatus={connectionStatus} />
        <main className="page-container page-container-narrow">
          <div className="card">Loading final standings...</div>
        </main>
      </>
    );
  }

  if (loadError || !snapshot) {
    return (
      <>
        <Navbar connectionStatus={connectionStatus} />
        <main className="page-container page-container-narrow">
          <section className="card">
            <h2>Results unavailable</h2>
            <p className="error-banner" role="alert">{loadError || 'Game not found'}</p>
            <Link to="/" className="btn btn-primary">Back to Home</Link>
          </section>
        </main>
      </>
    );
  }

  const top = snapshot.topLeaderboard || [];
  const first = top[0];
  const second = top[1];
  const third = top[2];

  return (
    <>
      <Navbar connectionStatus={connectionStatus} />
      <main className="page-container page-container-narrow">
        <header className="hero-header">
          <span className="page-eyebrow">FINAL STANDINGS</span>
          <h1>{snapshot.title || 'Quiz Complete'}</h1>
          <p className="hero-subtitle">
            {snapshot.playerCount || 0} players competed across {snapshot.totalQuestions || 0} questions
          </p>
        </header>

        {!isHost && snapshot.myRank != null && (
          <section className="card my-final-card">
            <span className="stat-label">YOUR FINAL RESULT</span>
            <div className="final-stats-row">
              <strong>Rank #{snapshot.myRank}</strong>
              <span>{(snapshot.myScore ?? 0).toLocaleString()} pts</span>
            </div>
            <div className="center-actions" style={{ marginTop: 12 }}>
              <button type="button" className="btn btn-secondary btn-sm" onClick={handleShare}>
                {shared ? 'Copied Summary!' : 'Copy Result Summary'}
              </button>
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

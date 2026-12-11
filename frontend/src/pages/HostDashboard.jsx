import { useMemo, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { quizApi } from '../api/client';
import { ConnectionBadge } from '../components/ConnectionBadge';
import { Leaderboard } from '../components/Leaderboard';
import { QuestionCard } from '../components/QuestionCard';
import { useGameState } from '../hooks/useGameState';
import { Results } from './Results';

export function HostDashboard() {
  const { gameId } = useParams();
  const [actionError, setActionError] = useState('');
  const [busy, setBusy] = useState(false);
  const [copied, setCopied] = useState('');

  const hostSecret = useMemo(() => {
    try {
      const raw = localStorage.getItem(`quiz_host_${gameId}`);
      return raw ? JSON.parse(raw).hostSecret : null;
    } catch {
      return null;
    }
  }, [gameId]);

  const {
    snapshot,
    applySnapshot,
    loading,
    error,
    connectionStatus,
    getRemainingMs
  } = useGameState({ gameId, role: 'host' });

  const runHostAction = async (fn) => {
    setActionError('');
    setBusy(true);
    try {
      const updated = await fn();
      applySnapshot(updated);
    } catch (err) {
      setActionError(err.message || 'Action failed');
    } finally {
      setBusy(false);
    }
  };

  const copyText = async (text, label) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(label);
      setTimeout(() => setCopied(''), 2000);
    } catch {
      // clipboard fallback omitted
    }
  };

  if (loading) {
    return <main className="page-container"><div className="card">Loading host dashboard...</div></main>;
  }

  if (error || !snapshot) {
    return (
      <main className="page-container">
        <div className="card">
          <h2>Unable to load game</h2>
          <p className="error-banner">{error || 'Game not found'}</p>
          <Link to="/" className="btn btn-primary">Back Home</Link>
        </div>
      </main>
    );
  }

  if (snapshot.state === 'FINISHED') {
    return <Results snapshot={snapshot} isHost />;
  }

  const shareUrl = `${window.location.origin}/?code=${snapshot.joinCode}`;
  const answerPct = snapshot.playerCount > 0
    ? Math.min(100, Math.round((snapshot.answeredCount / snapshot.playerCount) * 100))
    : 0;
  const hasMoreQuestions = snapshot.currentQuestionIndex + 1 < snapshot.totalQuestions;

  return (
    <main className="page-container">
      <header className="top-bar">
        <div>
          <span className="pill">HOST CONSOLE</span>
          <h1 className="page-title">{snapshot.title}</h1>
        </div>
        <ConnectionBadge status={connectionStatus} />
      </header>

      <section className="card host-hero">
        <div className="join-code-box">
          <span className="muted-text">JOIN CODE</span>
          <div className="join-code-value">{snapshot.joinCode}</div>
          <div className="row-actions">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => copyText(snapshot.joinCode, 'code')}
            >
              {copied === 'code' ? 'Copied Code!' : 'Copy Code'}
            </button>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={() => copyText(shareUrl, 'link')}
            >
              {copied === 'link' ? 'Copied Link!' : 'Copy Invite Link'}
            </button>
          </div>
        </div>

        <div className="stats-grid">
          <div className="stat-box">
            <span className="stat-label">State</span>
            <strong className="stat-value">{snapshot.state}</strong>
          </div>
          <div className="stat-box">
            <span className="stat-label">Players Joined</span>
            <strong className="stat-value">{snapshot.playerCount}</strong>
          </div>
          <div className="stat-box">
            <span className="stat-label">Progress</span>
            <strong className="stat-value">
              {Math.max(0, snapshot.currentQuestionIndex + 1)} / {snapshot.totalQuestions}
            </strong>
          </div>
          <div className="stat-box">
            <span className="stat-label">Answered</span>
            <strong className="stat-value">
              {snapshot.answeredCount} / {snapshot.playerCount}
            </strong>
          </div>
        </div>

        {(snapshot.state === 'QUESTION_OPEN' || snapshot.state === 'QUESTION_CLOSED') && (
          <div className="answered-progress-wrap">
            <div className="countdown-header">
              <span className="muted-text">Live Answer Participation</span>
              <span>{answerPct}%</span>
            </div>
            <div className="countdown-track">
              <div className="countdown-bar participation-bar" style={{ width: `${answerPct}%` }} />
            </div>
          </div>
        )}

        {actionError && <p className="error-banner" role="alert">{actionError}</p>}

        <div className="host-controls">
          {snapshot.state === 'WAITING' && (
            <button
              type="button"
              className="btn btn-primary btn-lg"
              disabled={busy}
              onClick={() => runHostAction(() => quizApi.startGame(gameId, hostSecret))}
            >
              {busy ? 'Starting...' : 'Start Game (Send Q1)'}
            </button>
          )}

          {snapshot.state === 'QUESTION_CLOSED' && (
            <button
              type="button"
              className="btn btn-primary btn-lg"
              disabled={busy}
              onClick={() => runHostAction(() => quizApi.nextQuestion(gameId, hostSecret))}
            >
              {busy
                ? 'Advancing...'
                : hasMoreQuestions
                  ? `Send Next Question (Q${snapshot.currentQuestionIndex + 2})`
                  : 'Show Final Podium'}
            </button>
          )}

          <button
            type="button"
            className="btn btn-danger"
            disabled={busy}
            onClick={() => runHostAction(() => quizApi.endGame(gameId, hostSecret))}
          >
            End Game
          </button>
        </div>
      </section>

      {snapshot.currentQuestion && (
        <QuestionCard
          question={snapshot.currentQuestion}
          isOpen={snapshot.state === 'QUESTION_OPEN'}
          isClosed={snapshot.state === 'QUESTION_CLOSED'}
          selectedOption={null}
          correctIndex={snapshot.correctIndex}
          disabled
          getRemainingMs={getRemainingMs}
        />
      )}

      {(snapshot.state === 'QUESTION_CLOSED' || snapshot.topLeaderboard?.length > 0) && (
        <Leaderboard entries={snapshot.topLeaderboard} />
      )}
    </main>
  );
}

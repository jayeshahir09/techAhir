import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { quizApi } from '../api/client';
import { Leaderboard } from '../components/Leaderboard';
import { Navbar } from '../components/Navbar';
import { QuestionCard } from '../components/QuestionCard';
import { useGameState } from '../hooks/useGameState';
import { playCue } from '../utils/sound';
import { Results } from './Results';

export function HostDashboard() {
  const { gameId } = useParams();
  const [actionError, setActionError] = useState('');
  const [busy, setBusy] = useState(false);
  const [copied, setCopied] = useState('');
  const [soundEnabled, setSoundEnabled] = useState(false);
  const prevStateRef = useRef(null);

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

  useEffect(() => {
    if (!snapshot?.state) return;
    if (prevStateRef.current !== snapshot.state) {
      if (snapshot.state === 'QUESTION_OPEN') {
        playCue('open', soundEnabled);
      } else if (snapshot.state === 'QUESTION_CLOSED') {
        playCue('correct', soundEnabled);
      }
      prevStateRef.current = snapshot.state;
    }
  }, [snapshot?.state, soundEnabled]);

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
      setTimeout(() => setCopied(''), 2200);
    } catch {
      // clipboard fallback omitted
    }
  };

  // Keyboard shortcut: Space to Start or Advance when waiting/closed
  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.code !== 'Space' || busy || !snapshot) return;
      const tag = document.activeElement?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'BUTTON') return;
      if (snapshot.state === 'WAITING') {
        e.preventDefault();
        runHostAction(() => quizApi.startGame(gameId, hostSecret));
      } else if (snapshot.state === 'QUESTION_CLOSED') {
        e.preventDefault();
        runHostAction(() => quizApi.nextQuestion(gameId, hostSecret));
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  });

  if (loading) {
    return (
      <>
        <Navbar connectionStatus={connectionStatus} />
        <main className="page-container page-container-wide">
          <div className="card">Loading host control room...</div>
        </main>
      </>
    );
  }

  if (error || !snapshot) {
    return (
      <>
        <Navbar connectionStatus={connectionStatus} />
        <main className="page-container page-container-narrow">
          <div className="card">
            <h2>Unable to load game</h2>
            <p className="error-banner" role="alert">{error || 'Game not found'}</p>
            <Link to="/" className="btn btn-primary">Back Home</Link>
          </div>
        </main>
      </>
    );
  }

  if (snapshot.state === 'FINISHED') {
    return <Results snapshot={snapshot} isHost connectionStatus={connectionStatus} />;
  }

  const shareUrl = `${window.location.origin}/?code=${snapshot.joinCode}`;
  const answerPct = snapshot.playerCount > 0
    ? Math.min(100, Math.round((snapshot.answeredCount / snapshot.playerCount) * 100))
    : 0;
  const allAnswered = snapshot.playerCount > 0 && snapshot.answeredCount >= snapshot.playerCount;
  const hasMoreQuestions = snapshot.currentQuestionIndex + 1 < snapshot.totalQuestions;

  return (
    <>
      <Navbar connectionStatus={connectionStatus} />
      <main className="page-container page-container-wide">
        <div className="top-bar">
          <div>
            <span className="page-eyebrow">HOST CONTROL ROOM</span>
            <h1 className="page-title">{snapshot.title}</h1>
          </div>
          <div className="row-actions">
            <button
              type="button"
              className={`btn btn-sm ${soundEnabled ? 'btn-secondary' : 'btn-ghost'}`}
              onClick={() => setSoundEnabled((prev) => !prev)}
            >
              {soundEnabled ? 'Sound: On' : 'Sound: Off'}
            </button>
            <span className="meta-chip hide-mobile">Space: Start / Advance</span>
          </div>
        </div>

        <div className="host-workspace-grid">
          <div className="host-stage-col">
            <section className="card host-hero">
              <div className="host-top-grid">
                <div className="join-code-box">
                  <span className="stat-label">JOIN CODE</span>
                  <div className="join-code-value">{snapshot.joinCode}</div>
                  <div className="row-actions">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => copyText(snapshot.joinCode, 'code')}
                    >
                      {copied === 'code' ? 'Copied Code' : 'Copy Code'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => copyText(shareUrl, 'link')}
                    >
                      {copied === 'link' ? 'Copied Link' : 'Invite Link'}
                    </button>
                  </div>
                </div>

                <div className="stats-grid">
                  <div className="stat-box">
                    <span className="stat-label">Session State</span>
                    <strong className="stat-value state-pill">{snapshot.state}</strong>
                  </div>
                  <div className="stat-box">
                    <span className="stat-label">Players Joined</span>
                    <strong className="stat-value">{snapshot.playerCount}</strong>
                  </div>
                  <div className="stat-box">
                    <span className="stat-label">Question</span>
                    <strong className="stat-value">
                      {Math.max(0, snapshot.currentQuestionIndex + 1)} / {snapshot.totalQuestions}
                    </strong>
                  </div>
                  <div className="stat-box">
                    <span className="stat-label">Responses</span>
                    <strong className="stat-value">
                      {snapshot.answeredCount} / {snapshot.playerCount}
                    </strong>
                  </div>
                </div>
              </div>

              {(snapshot.state === 'QUESTION_OPEN' || snapshot.state === 'QUESTION_CLOSED') && (
                <div className="answered-progress-wrap">
                  <div className="countdown-header">
                    <span className="muted-text">
                      Answer Participation {allAnswered && snapshot.state === 'QUESTION_OPEN' ? '— All players answered!' : ''}
                    </span>
                    <span className="countdown-value">{answerPct}%</span>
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

                {snapshot.state === 'QUESTION_OPEN' && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-lg"
                    disabled={busy}
                    onClick={() => runHostAction(() => quizApi.closeQuestion(gameId, hostSecret))}
                  >
                    {busy ? 'Closing...' : (allAnswered ? 'All Answered — Close Round Now' : 'Close Question Early')}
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

            {snapshot.state === 'WAITING' && (
              <section className="card host-waiting-guide">
                <h3>Pre-Show Checklist</h3>
                <ol className="checklist-steps">
                  <li>
                    Share join code <strong>{snapshot.joinCode}</strong> or click <strong>Invite Link</strong>.
                  </li>
                  <li>
                    Confirm players appear in <strong>Players Joined</strong> ({snapshot.playerCount} ready).
                  </li>
                  <li>
                    Click <strong>Start Game (Send Q1)</strong> to open Question 1 simultaneously across all devices.
                  </li>
                </ol>
              </section>
            )}

            {snapshot.currentQuestion && (
              <QuestionCard
                question={snapshot.currentQuestion}
                isOpen={snapshot.state === 'QUESTION_OPEN'}
                isClosed={snapshot.state === 'QUESTION_CLOSED'}
                selectedOption={null}
                correctIndex={snapshot.correctIndex}
                optionCounts={snapshot.optionCounts}
                disabled
                getRemainingMs={getRemainingMs}
              />
            )}
          </div>

          <aside className="host-sidebar-col">
            <section className="card">
              <div className="card-header-row">
                <h3>Round Stepper</h3>
                <span className="muted-text">{snapshot.totalQuestions} rounds</span>
              </div>
              <div className="round-stepper-grid">
                {Array.from({ length: snapshot.totalQuestions }, (_, idx) => {
                  const isCurrent = idx === snapshot.currentQuestionIndex;
                  const isDone = idx < snapshot.currentQuestionIndex || (isCurrent && snapshot.state === 'QUESTION_CLOSED');
                  const statusClass = isCurrent && snapshot.state === 'QUESTION_OPEN'
                    ? 'step-live'
                    : isDone
                      ? 'step-done'
                      : 'step-upcoming';
                  return (
                    <span key={idx} className={`round-step ${statusClass}`}>
                      Q{idx + 1}
                    </span>
                  );
                })}
              </div>
            </section>

            <section className="card">
              <div className="card-header-row">
                <h3>Lobby Roster</h3>
                <span className="muted-text">{snapshot.playerCount} joined</span>
              </div>
              {snapshot.recentPlayers?.length ? (
                <div className="roster-chips">
                  {snapshot.recentPlayers.map((name, i) => (
                    <span key={i} className="meta-chip">{name}</span>
                  ))}
                  {snapshot.playerCount > snapshot.recentPlayers.length && (
                    <span className="meta-chip">
                      +{snapshot.playerCount - snapshot.recentPlayers.length} more
                    </span>
                  )}
                </div>
              ) : (
                <p className="muted-text">Waiting for players to enter code {snapshot.joinCode}...</p>
              )}
            </section>

            <Leaderboard
              entries={snapshot.topLeaderboard}
              title={snapshot.state === 'WAITING' ? 'Standings (Pre-Game)' : 'Live Top 10 Standings'}
            />
          </aside>
        </div>
      </main>
    </>
  );
}

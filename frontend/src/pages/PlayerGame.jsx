import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, Navigate, useNavigate, useParams } from 'react-router-dom';
import { Leaderboard } from '../components/Leaderboard';
import { Navbar } from '../components/Navbar';
import { QuestionCard } from '../components/QuestionCard';
import { useGameState } from '../hooks/useGameState';
import { playCue } from '../utils/sound';
import { Results } from './Results';

const LETTERS = ['A', 'B', 'C', 'D'];

export function PlayerGame() {
  const { gameId } = useParams();
  const navigate = useNavigate();
  const [localSelection, setLocalSelection] = useState(null);
  const [uiNotice, setUiNotice] = useState('');
  const [clockExpired, setClockExpired] = useState(false);
  const [soundEnabled, setSoundEnabled] = useState(false);
  const prevQuestionIdRef = useRef(null);

  const session = useMemo(() => {
    try {
      const raw = localStorage.getItem(`quiz_player_${gameId}`);
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  }, [gameId]);

  const {
    snapshot,
    loading,
    error,
    errorCode,
    connectionStatus,
    ackInfo,
    personalResult,
    getRemainingMs,
    submitAnswer
  } = useGameState({ gameId, role: 'player', session });

  const questionId = snapshot?.currentQuestion?.questionId;
  const deadlineAt = snapshot?.currentQuestion?.deadlineAt;
  const isOpen = snapshot?.state === 'QUESTION_OPEN';
  const isClosed = snapshot?.state === 'QUESTION_CLOSED';

  useEffect(() => {
    if (errorCode === 'INVALID_RECONNECT_TOKEN' || errorCode === 'GAME_NOT_FOUND') {
      localStorage.removeItem(`quiz_player_${gameId}`);
      localStorage.removeItem('quiz_active_session');
      const friendly = errorCode === 'GAME_NOT_FOUND'
        ? 'Game session no longer exists (the server uses in-memory storage, so active games reset on restart). Please join a new game.'
        : (error || 'Your session token is invalid or expired. Please rejoin.');
      navigate('/', { replace: true, state: { error: friendly } });
    }
  }, [errorCode, error, gameId, navigate]);

  useEffect(() => {
    if (isOpen && questionId && prevQuestionIdRef.current !== questionId) {
      prevQuestionIdRef.current = questionId;
      playCue('open', soundEnabled);
    }
  }, [isOpen, questionId, soundEnabled]);

  useEffect(() => {
    if (personalResult) {
      playCue(personalResult.correct ? 'correct' : 'wrong', soundEnabled);
    }
  }, [personalResult, soundEnabled]);

  useEffect(() => {
    if (snapshot?.alreadyAnswered && snapshot?.myAnswer) {
      setLocalSelection(snapshot.myAnswer.selectedOption);
    } else if (snapshot?.state === 'QUESTION_OPEN') {
      setLocalSelection(null);
    }
    setUiNotice('');
  }, [questionId, snapshot?.alreadyAnswered, snapshot?.myAnswer, snapshot?.state]);

  useEffect(() => {
    if (ackInfo && (ackInfo.status === 'TIME_UP' || ackInfo.status === 'RATE_LIMITED' || ackInfo.status === 'INVALID')) {
      setLocalSelection(null);
    }
  }, [ackInfo]);

  useEffect(() => {
    if (!isOpen || !deadlineAt) {
      setClockExpired(false);
      return undefined;
    }
    const check = () => setClockExpired(getRemainingMs(deadlineAt) <= 0);
    check();
    const id = setInterval(check, 50);
    return () => clearInterval(id);
  }, [isOpen, deadlineAt, getRemainingMs]);

  const handleSelectOption = (optionIndex) => {
    if (!isOpen || !questionId || snapshot?.alreadyAnswered || localSelection !== null) {
      return;
    }
    setLocalSelection(optionIndex);
    setUiNotice('');
    const sent = submitAnswer(questionId, optionIndex);
    if (!sent) {
      setLocalSelection(null);
      setUiNotice('Connection dropped — reconnecting. Please tap again once connected.');
    }
  };

  useEffect(() => {
    const onKeyDown = (e) => {
      if (!isOpen || snapshot?.alreadyAnswered || localSelection !== null) {
        return;
      }
      const idx = ['1', '2', '3', '4'].indexOf(e.key);
      if (idx !== -1) {
        handleSelectOption(idx);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  });

  if (!session) {
    return (
      <Navigate
        to="/"
        replace
        state={{ error: 'No saved player session found for that game. Please enter a join code.' }}
      />
    );
  }

  if (loading) {
    return (
      <>
        <Navbar connectionStatus={connectionStatus} />
        <main className="page-container page-container-narrow">
          <div className="card">Connecting to live session...</div>
        </main>
      </>
    );
  }

  if (error || !snapshot) {
    return (
      <>
        <Navbar connectionStatus={connectionStatus} />
        <main className="page-container page-container-narrow">
          <section className="card">
            <h2>Could not join show</h2>
            <p className="error-banner" role="alert">{error || 'Unable to load game state'}</p>
            <Link to="/" className="btn btn-primary">Back to Join Screen</Link>
          </section>
        </main>
      </>
    );
  }

  if (snapshot.state === 'FINISHED') {
    return <Results snapshot={snapshot} currentPlayerId={session.playerId} connectionStatus={connectionStatus} />;
  }

  const lockedSelection = snapshot.myAnswer?.selectedOption ?? localSelection;
  const isLocked = Boolean(snapshot.alreadyAnswered || localSelection !== null);
  const disableOptions = !isOpen || isLocked;
  const lockedLabel = lockedSelection != null && snapshot.currentQuestion?.options?.[lockedSelection]
    ? `${LETTERS[lockedSelection]}: ${snapshot.currentQuestion.options[lockedSelection]}`
    : null;
  const hasMoreQuestions = snapshot.currentQuestionIndex + 1 < snapshot.totalQuestions;

  const roundResult = personalResult || (isClosed && snapshot.myAnswer ? {
    correct: snapshot.myAnswer.correct,
    pointsAwarded: snapshot.myAnswer.pointsAwarded,
    totalScore: snapshot.myScore,
    rank: snapshot.myRank,
    streak: snapshot.myStreak,
    totalPlayers: snapshot.playerCount
  } : null);

  const activeStreak = roundResult?.streak ?? snapshot.myStreak ?? 0;

  return (
    <>
      <Navbar connectionStatus={connectionStatus} />
      <main className="page-container page-container-narrow">
        <div className="top-bar">
          <div>
            <span className="page-eyebrow">ROOM {snapshot.joinCode}</span>
            <h1 className="page-title">{snapshot.title}</h1>
          </div>
          <button
            type="button"
            className={`btn btn-sm ${soundEnabled ? 'btn-secondary' : 'btn-ghost'}`}
            onClick={() => setSoundEnabled((prev) => !prev)}
          >
            {soundEnabled ? 'Sound: On' : 'Sound: Off'}
          </button>
        </div>

        <section className="player-status-strip">
          <div>
            <span className="stat-label">Player</span>
            <strong>{snapshot.nickname || session.nickname}</strong>
          </div>
          <div>
            <span className="stat-label">Score</span>
            <strong>{(snapshot.myScore ?? 0).toLocaleString()} pts</strong>
          </div>
          <div>
            <span className="stat-label">Rank</span>
            <strong>{snapshot.myRank ? `#${snapshot.myRank} / ${snapshot.playerCount}` : `${snapshot.playerCount} online`}</strong>
          </div>
        </section>

        {snapshot.state === 'WAITING' && (
          <section className="card lobby-waiting-card">
            <div className="pulse-ring" aria-hidden="true">
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M5 12.55a11 11 0 0 1 14.08 0" />
                <path d="M1.42 9a16 16 0 0 1 21.16 0" />
                <path d="M8.53 16.11a6 6 0 0 1 6.95 0" />
                <line x1="12" y1="20" x2="12.01" y2="20" />
              </svg>
            </div>
            <h2>Waiting for host to start</h2>
            <div className="lobby-count-hero">
              {snapshot.playerCount} {snapshot.playerCount === 1 ? 'player' : 'players'} in lobby
            </div>
            <p className="muted-text">
              Questions appear simultaneously on all devices for 10 seconds.
            </p>
            <span className="scoring-tip">
              Scoring: 500 base + up to 500 speed bonus per correct answer
            </span>
          </section>
        )}

        {(isOpen || isClosed) && snapshot.currentQuestion && (
          <>
            {isOpen && ackInfo && (
              <div
                className={`status-banner ${ackInfo.status === 'ACCEPTED' ? 'banner-ok' : 'banner-warn'}`}
                role="status"
                aria-live="polite"
              >
                {ackInfo.status === 'ACCEPTED'
                  ? `Answer locked in${lockedLabel ? ` (${lockedLabel})` : ''} — waiting for round timer to finish.`
                  : `${ackInfo.status}: ${ackInfo.message}`}
              </div>
            )}

            {isOpen && !ackInfo && isLocked && (
              <div className="status-banner banner-ok" role="status" aria-live="polite">
                Submitting answer...
              </div>
            )}

            {isOpen && clockExpired && !isLocked && !ackInfo && (
              <div className="status-banner banner-warn" role="status" aria-live="polite">
                Time&apos;s up — closing round...
              </div>
            )}

            {uiNotice && (
              <div className="error-banner" role="alert">{uiNotice}</div>
            )}

            {isClosed && roundResult && (
              <section
                className={`card result-banner ${roundResult.correct ? 'result-correct' : 'result-wrong'}`}
                role="status"
                aria-live="polite"
              >
                <div className="result-banner-main">
                  <div className="card-header-row" style={{ marginBottom: 0 }}>
                    <strong>
                      {roundResult.correct
                        ? `Correct! +${roundResult.pointsAwarded} pts`
                        : lockedSelection != null
                          ? 'Incorrect (+0 pts)'
                          : "Time's up — no answer (+0 pts)"}
                    </strong>
                    {activeStreak >= 2 && (
                      <span className="streak-pill">{activeStreak}x Streak</span>
                    )}
                  </div>
                  <span className="muted-text">
                    Rank #{roundResult.rank || snapshot.myRank || '-'} of {roundResult.totalPlayers || snapshot.playerCount}
                    {' • '}
                    {(roundResult.totalScore ?? snapshot.myScore ?? 0).toLocaleString()} pts total
                  </span>
                </div>
              </section>
            )}

            <QuestionCard
              question={snapshot.currentQuestion}
              isOpen={isOpen}
              isClosed={isClosed}
              selectedOption={lockedSelection}
              correctIndex={snapshot.correctIndex}
              optionCounts={snapshot.optionCounts}
              disabled={disableOptions}
              getRemainingMs={getRemainingMs}
              onSelectOption={handleSelectOption}
            />

            {isClosed && (
              <p className="next-round-hint muted-text">
                {hasMoreQuestions
                  ? 'Waiting for host to launch the next question...'
                  : 'Waiting for host to reveal the final podium...'}
              </p>
            )}
          </>
        )}

        {isClosed && (
          <Leaderboard
            entries={snapshot.topLeaderboard}
            currentPlayerId={session.playerId}
          />
        )}
      </main>
    </>
  );
}

import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { quizApi } from '../api/client';
import { Navbar } from '../components/Navbar';
import { QUIZ_PRESETS, SAMPLE_QUIZ } from '../data/sampleQuiz';

const EMPTY_QUESTION = () => ({
  text: '',
  options: ['', '', '', ''],
  correctIndex: 0,
  timeLimitSeconds: 10
});

const LETTERS = ['A', 'B', 'C', 'D'];

export function Home() {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const initialCode = (searchParams.get('code') || '').toUpperCase().slice(0, 6);

  const [tab, setTab] = useState('join');
  const [joinCode, setJoinCode] = useState(initialCode);
  const [nickname, setNickname] = useState('');
  const [joinError, setJoinError] = useState(() => location.state?.error || '');
  const [joining, setJoining] = useState(false);

  const [title, setTitle] = useState('9 PM Live Quiz Show');
  const [questions, setQuestions] = useState([EMPTY_QUESTION()]);
  const [collapsedMap, setCollapsedMap] = useState({});
  const [hostError, setHostError] = useState('');
  const [creating, setCreating] = useState(false);

  const [savedSession, setSavedSession] = useState(null);
  const [recentGames, setRecentGames] = useState([]);
  const fileInputRef = useRef(null);

  useEffect(() => {
    try {
      const raw = localStorage.getItem('quiz_active_session');
      if (raw) {
        const parsed = JSON.parse(raw);
        if (parsed?.gameId && parsed?.reconnectToken) {
          setSavedSession(parsed);
        }
      }
    } catch {
      // ignore corrupted storage
    }

    quizApi.getHistory()
      .then((items) => {
        if (Array.isArray(items)) {
          setRecentGames(items.filter((g) => g.state === 'FINISHED').slice(0, 5));
        }
      })
      .catch(() => {
        // history is optional if backend is offline on initial render
      });
  }, []);

  const handleJoin = async (e) => {
    e.preventDefault();
    setJoinError('');
    const code = joinCode.trim().toUpperCase();
    const name = nickname.trim();

    if (code.length !== 6) {
      setJoinError('Please enter a valid 6-character join code.');
      return;
    }
    if (!name) {
      setJoinError('Please enter a nickname.');
      return;
    }

    setJoining(true);
    try {
      const res = await quizApi.joinGame(code, name);
      const session = {
        gameId: res.gameId,
        joinCode: res.joinCode,
        title: res.title,
        playerId: res.playerId,
        reconnectToken: res.reconnectToken,
        nickname: res.nickname
      };
      localStorage.setItem(`quiz_player_${res.gameId}`, JSON.stringify(session));
      localStorage.setItem('quiz_active_session', JSON.stringify(session));
      navigate(`/play/${res.gameId}`);
    } catch (err) {
      setJoinError(err.message || 'Unable to join game.');
    } finally {
      setJoining(false);
    }
  };

  const handleResume = () => {
    if (savedSession?.gameId) {
      navigate(`/play/${savedSession.gameId}`);
    }
  };

  const handleClearSaved = () => {
    if (savedSession?.gameId) {
      localStorage.removeItem(`quiz_player_${savedSession.gameId}`);
    }
    localStorage.removeItem('quiz_active_session');
    setSavedSession(null);
  };

  const applyPreset = (quizObj) => {
    setTitle(quizObj.title);
    setQuestions(quizObj.questions.map((q) => ({ ...q, options: [...q.options] })));
    setCollapsedMap({});
    setHostError('');
  };

  const handleLoadSample = () => {
    applyPreset(SAMPLE_QUIZ);
  };

  const handleExportJson = () => {
    const payload = JSON.stringify({ title: title.trim() || 'Live Quiz', questions }, null, 2);
    const blob = new Blob([payload], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${(title.trim() || 'quiz').toLowerCase().replace(/[^a-z0-9]+/g, '-')}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleImportJson = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setHostError('');
    try {
      const parsed = JSON.parse(await file.text());
      if (!parsed || typeof parsed.title !== 'string' || !Array.isArray(parsed.questions) || parsed.questions.length === 0) {
        throw new Error('JSON must have "title" and a non-empty "questions" array.');
      }
      const normalized = parsed.questions.slice(0, 50).map((q, idx) => {
        if (!q.text || !Array.isArray(q.options) || q.options.length !== 4) {
          throw new Error(`Invalid question at index ${idx + 1} (needs text + 4 options).`);
        }
        return {
          text: String(q.text),
          options: q.options.map((o) => String(o)),
          correctIndex: Math.min(3, Math.max(0, Number(q.correctIndex) || 0)),
          timeLimitSeconds: Math.min(120, Math.max(3, Number(q.timeLimitSeconds) || 10))
        };
      });
      applyPreset({ title: parsed.title, questions: normalized });
    } catch (err) {
      setHostError(err.message || 'Failed to import JSON quiz.');
    } finally {
      e.target.value = '';
    }
  };

  const updateQuestion = (qIndex, updater) => {
    setQuestions((prev) => prev.map((q, idx) => (idx === qIndex ? updater(q) : q)));
  };

  const moveQuestion = (idx, delta) => {
    const target = idx + delta;
    if (target < 0 || target >= questions.length) return;
    setQuestions((prev) => {
      const copy = [...prev];
      const [item] = copy.splice(idx, 1);
      copy.splice(target, 0, item);
      return copy;
    });
  };

  const duplicateQuestion = (idx) => {
    setQuestions((prev) => {
      const copy = [...prev];
      const src = prev[idx];
      copy.splice(idx + 1, 0, { ...src, options: [...src.options] });
      return copy;
    });
  };

  const toggleCollapseAll = (collapse) => {
    const next = {};
    if (collapse) {
      questions.forEach((_, idx) => {
        next[idx] = true;
      });
    }
    setCollapsedMap(next);
  };

  const handleCreateGame = async (e) => {
    e.preventDefault();
    setHostError('');

    if (!title.trim()) {
      setHostError('Game title is required.');
      return;
    }
    for (let i = 0; i < questions.length; i++) {
      const q = questions[i];
      if (!q.text.trim()) {
        setHostError(`Question ${i + 1} needs text.`);
        setCollapsedMap((prev) => ({ ...prev, [i]: false }));
        return;
      }
      if (q.options.some((o) => !o.trim())) {
        setHostError(`Question ${i + 1} must have all 4 options filled in.`);
        setCollapsedMap((prev) => ({ ...prev, [i]: false }));
        return;
      }
    }

    setCreating(true);
    try {
      const res = await quizApi.createGame({ title: title.trim(), questions });
      localStorage.setItem(`quiz_host_${res.gameId}`, JSON.stringify({
        gameId: res.gameId,
        joinCode: res.joinCode,
        title: res.title,
        hostSecret: res.hostSecret
      }));
      navigate(`/host/${res.gameId}`);
    } catch (err) {
      setHostError(err.message || 'Failed to create game.');
    } finally {
      setCreating(false);
    }
  };

  const totalSeconds = questions.reduce((sum, q) => sum + (Number(q.timeLimitSeconds) || 10), 0);
  const allCollapsed = questions.length > 0 && questions.every((_, i) => collapsedMap[i]);

  return (
    <>
      <Navbar />
      <main className={`page-container ${tab === 'join' ? 'page-container-narrow' : 'page-container-studio'}`}>
        <section className="hero-header">
          <h1>Live Interactive Quiz</h1>
          <p className="hero-subtitle">
            Real-time synced questions, speed-based scoring, and resilient mobile reconnection.
          </p>
          <div className="hero-meta-row" aria-hidden="true">
            <span className="meta-chip">10s Server-Synced Timer</span>
            <span className="meta-chip">Live Top-10 Standings</span>
            <span className="meta-chip">PostgreSQL Show History</span>
          </div>
        </section>

        {initialCode && (
          <section className="status-banner banner-ok" role="status">
            Invited to Room <strong>{initialCode}</strong> — enter your nickname below to join.
          </section>
        )}

        {savedSession && (
          <section className="card resume-banner">
            <div>
              <strong>Active session detected</strong>
              <p className="muted-text">
                {savedSession.title} • {savedSession.nickname} ({savedSession.joinCode})
              </p>
            </div>
            <div className="row-actions">
              <button type="button" className="btn btn-primary btn-sm" onClick={handleResume}>
                Rejoin Game
              </button>
              <button type="button" className="btn btn-ghost btn-sm" onClick={handleClearSaved}>
                Dismiss
              </button>
            </div>
          </section>
        )}

        <div className="tabs" role="tablist">
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'join'}
            className={`tab-btn ${tab === 'join' ? 'tab-active' : ''}`}
            onClick={() => setTab('join')}
          >
            Join Quiz
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'host'}
            className={`tab-btn ${tab === 'host' ? 'tab-active' : ''}`}
            onClick={() => setTab('host')}
          >
            Host a Quiz
          </button>
        </div>

        {tab === 'join' ? (
          <section className="card">
            <h2>Join a Live Session</h2>
            <form onSubmit={handleJoin} className="stack-form">
              <label className="field">
                <span>6-Character Join Code</span>
                <input
                  type="text"
                  value={joinCode}
                  onChange={(e) => setJoinCode(e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 6))}
                  placeholder="X7K9P2"
                  maxLength={6}
                  autoComplete="off"
                  className="input-code"
                />
              </label>

              <label className="field">
                <span>Your Nickname</span>
                <input
                  type="text"
                  value={nickname}
                  onChange={(e) => setNickname(e.target.value)}
                  placeholder="Enter a unique display name"
                  maxLength={24}
                  autoComplete="off"
                />
              </label>

              {joinError && <p className="error-banner" role="alert">{joinError}</p>}

              <button type="submit" className="btn btn-primary btn-lg" disabled={joining}>
                {joining ? 'Connecting...' : 'Join Live Quiz'}
              </button>
            </form>
          </section>
        ) : (
          <section className="card">
            <div className="card-header-row">
              <div>
                <h2>Host Studio</h2>
                <p className="muted-text">
                  {questions.length} {questions.length === 1 ? 'question' : 'questions'} · ~{totalSeconds}s active play time
                </p>
              </div>
              <div className="row-actions">
                <select
                  aria-label="Load quiz preset"
                  className="preset-select"
                  defaultValue=""
                  onChange={(e) => {
                    const preset = QUIZ_PRESETS.find((p) => p.id === e.target.value);
                    if (preset) applyPreset(preset.quiz);
                    e.target.value = '';
                  }}
                >
                  <option value="" disabled>Presets...</option>
                  {QUIZ_PRESETS.map((p) => (
                    <option key={p.id} value={p.id}>{p.label}</option>
                  ))}
                </select>
                {questions.length > 1 && (
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={() => toggleCollapseAll(!allCollapsed)}
                  >
                    {allCollapsed ? 'Expand All' : 'Collapse All'}
                  </button>
                )}
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => fileInputRef.current?.click()}>
                  Import JSON
                </button>
                <button type="button" className="btn btn-ghost btn-sm" onClick={handleExportJson}>
                  Export JSON
                </button>
                <input
                  ref={fileInputRef}
                  type="file"
                  accept=".json,application/json"
                  style={{ display: 'none' }}
                  onChange={handleImportJson}
                />
                <button type="button" className="btn btn-secondary btn-sm" onClick={handleLoadSample}>
                  Load sample quiz (8 questions)
                </button>
              </div>
            </div>

            <form onSubmit={handleCreateGame} className="stack-form">
              <label className="field">
                <span>Show Title</span>
                <input
                  type="text"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  maxLength={100}
                  placeholder="9 PM Live Quiz"
                />
              </label>

              <div className="questions-builder">
                {questions.map((q, qIdx) => {
                  const isCollapsed = Boolean(collapsedMap[qIdx]);
                  return (
                    <div key={qIdx} className="question-editor">
                      <div className="question-editor-header">
                        <div className="question-editor-title-wrap">
                          <span className="q-index-badge">Q{qIdx + 1}</span>
                          <span className="question-editor-preview">
                            {q.text.trim() ? q.text : 'Untitled question'}
                          </span>
                        </div>

                        <div className="row-actions">
                          <span className="meta-chip">{q.timeLimitSeconds}s · Ans {LETTERS[q.correctIndex]}</span>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm"
                            aria-label={`Move question ${qIdx + 1} up`}
                            disabled={qIdx === 0}
                            onClick={() => moveQuestion(qIdx, -1)}
                          >
                            ↑
                          </button>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm"
                            aria-label={`Move question ${qIdx + 1} down`}
                            disabled={qIdx === questions.length - 1}
                            onClick={() => moveQuestion(qIdx, 1)}
                          >
                            ↓
                          </button>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm"
                            onClick={() => duplicateQuestion(qIdx)}
                          >
                            Duplicate
                          </button>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm"
                            onClick={() => setCollapsedMap((prev) => ({ ...prev, [qIdx]: !isCollapsed }))}
                          >
                            {isCollapsed ? 'Edit' : 'Collapse'}
                          </button>
                          {questions.length > 1 && (
                            <button
                              type="button"
                              className="btn btn-danger btn-sm"
                              onClick={() => setQuestions((prev) => prev.filter((_, i) => i !== qIdx))}
                            >
                              Remove
                            </button>
                          )}
                        </div>
                      </div>

                      {!isCollapsed && (
                        <>
                          <label className="field">
                            <span>Prompt</span>
                            <input
                              type="text"
                              value={q.text}
                              onChange={(e) => updateQuestion(qIdx, (curr) => ({ ...curr, text: e.target.value }))}
                              placeholder="Ask something clear and concise..."
                              maxLength={300}
                            />
                          </label>

                          <div className="options-editor-grid">
                            {q.options.map((opt, optIdx) => (
                              <div
                                key={optIdx}
                                className={`option-editor-item ${q.correctIndex === optIdx ? 'option-editor-correct' : ''}`}
                              >
                                <label className="radio-label">
                                  <input
                                    type="radio"
                                    name={`correct-${qIdx}`}
                                    checked={q.correctIndex === optIdx}
                                    onChange={() => updateQuestion(qIdx, (curr) => ({ ...curr, correctIndex: optIdx }))}
                                  />
                                  <span>
                                    {q.correctIndex === optIdx
                                      ? `Option ${LETTERS[optIdx]} (Correct)`
                                      : `Option ${LETTERS[optIdx]}`}
                                  </span>
                                </label>
                                <input
                                  type="text"
                                  value={opt}
                                  onChange={(e) => updateQuestion(qIdx, (curr) => {
                                    const nextOpts = [...curr.options];
                                    nextOpts[optIdx] = e.target.value;
                                    return { ...curr, options: nextOpts };
                                  })}
                                  placeholder={`Option ${LETTERS[optIdx]}`}
                                  maxLength={120}
                                />
                              </div>
                            ))}
                          </div>

                          <label className="field field-inline">
                            <span>Time Limit (sec)</span>
                            <input
                              type="number"
                              min={3}
                              max={120}
                              value={q.timeLimitSeconds}
                              onChange={(e) => updateQuestion(qIdx, (curr) => ({
                                ...curr,
                                timeLimitSeconds: Number(e.target.value) || 10
                              }))}
                            />
                          </label>
                        </>
                      )}
                    </div>
                  );
                })}
              </div>

              <div className="row-actions">
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() => {
                    const nextIdx = questions.length;
                    setQuestions((prev) => [...prev, EMPTY_QUESTION()]);
                    setCollapsedMap((prev) => ({ ...prev, [nextIdx]: false }));
                  }}
                >
                  + Add Question
                </button>
              </div>

              {hostError && <p className="error-banner" role="alert">{hostError}</p>}

              <button type="submit" className="btn btn-primary btn-lg" disabled={creating}>
                {creating ? 'Creating Show...' : `Create Live Game (${questions.length} Qs)`}
              </button>
            </form>
          </section>
        )}

        {recentGames.length > 0 && (
          <section className="card">
            <div className="card-header-row">
              <h3>Recent Shows</h3>
              <span className="muted-text">Saved in PostgreSQL</span>
            </div>
            <div className="history-list">
              {recentGames.map((g) => {
                const winner = g.topLeaderboard?.[0];
                return (
                  <div key={g.gameId} className="history-row">
                    <div className="history-info">
                      <strong>{g.title}</strong>
                      <span className="muted-text">
                        Code {g.joinCode} · {g.totalQuestions} Qs
                        {winner ? ` · Winner: ${winner.nickname} (${winner.score.toLocaleString()} pts)` : ''}
                      </span>
                    </div>
                    <Link to={`/results/${g.gameId}`} className="btn btn-secondary btn-sm">
                      View Podium
                    </Link>
                  </div>
                );
              })}
            </div>
          </section>
        )}
      </main>
    </>
  );
}

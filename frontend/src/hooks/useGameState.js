import { useCallback, useEffect, useMemo, useState } from 'react';
import { quizApi } from '../api/client';
import { useServerClock } from './useServerClock';
import { useStomp } from './useStomp';

export function useGameState({ gameId, role, session }) {
  const [snapshot, setSnapshot] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [errorCode, setErrorCode] = useState(null);
  const [ackInfo, setAckInfo] = useState(null);
  const [personalResult, setPersonalResult] = useState(null);
  const { syncClock, getRemainingMs } = useServerClock();

  const applySnapshot = useCallback((data, rttMs = 0) => {
    syncClock(data.serverNow, rttMs);
    setSnapshot(data);
    setError(null);
    setErrorCode(null);
    if (data.state === 'QUESTION_OPEN') {
      setPersonalResult(null);
    }
    if (data.alreadyAnswered && data.myAnswer && data.state === 'QUESTION_OPEN') {
      setAckInfo({
        questionId: data.myAnswer.questionId,
        status: 'ACCEPTED',
        message: 'Answer locked in',
        selectedOption: data.myAnswer.selectedOption
      });
    } else if (data.state !== 'QUESTION_OPEN') {
      setAckInfo(null);
    }
  }, [syncClock]);

  const fetchSnapshot = useCallback(async () => {
    if (!gameId) return;
    const t0 = Date.now();
    try {
      let data;
      if (role === 'player' && session?.reconnectToken) {
        data = await quizApi.reconnect(gameId, session.reconnectToken);
      } else {
        data = await quizApi.getGameState(gameId, session?.playerId);
      }
      applySnapshot(data, Date.now() - t0);
    } catch (err) {
      setError(err.message || 'Failed to load game state');
      setErrorCode(err.code || 'HTTP_ERROR');
    } finally {
      setLoading(false);
    }
  }, [gameId, role, session?.reconnectToken, session?.playerId, applySnapshot]);

  useEffect(() => {
    setLoading(true);
    fetchSnapshot();
  }, [fetchSnapshot]);

  const connectHeaders = useMemo(() => {
    if (role === 'player' && session?.playerId && session?.reconnectToken) {
      return {
        playerId: session.playerId,
        reconnectToken: session.reconnectToken
      };
    }
    return {};
  }, [role, session?.playerId, session?.reconnectToken]);

  const subscriptions = useMemo(() => {
    if (!gameId) return {};
    const subs = {
      [`/topic/game/${gameId}/lobby`]: (event) => {
        syncClock(event.serverNow);
        setSnapshot((prev) => prev ? {
          ...prev,
          state: event.state,
          playerCount: event.playerCount,
          answeredCount: event.answeredCount,
          recentPlayers: event.recentPlayers?.length ? event.recentPlayers : prev.recentPlayers
        } : prev);
      },
      [`/topic/game/${gameId}/question`]: (event) => {
        syncClock(event.serverNow);
        setAckInfo(null);
        setPersonalResult(null);
        setSnapshot((prev) => prev ? {
          ...prev,
          state: 'QUESTION_OPEN',
          currentQuestionIndex: event.questionIndex,
          totalQuestions: event.totalQuestions,
          answeredCount: 0,
          correctIndex: null,
          optionCounts: null,
          alreadyAnswered: false,
          myAnswer: null,
          currentQuestion: {
            questionId: event.questionId,
            questionIndex: event.questionIndex,
            totalQuestions: event.totalQuestions,
            text: event.text,
            options: event.options,
            durationMs: event.durationMs,
            questionStartedAt: event.questionStartedAt,
            deadlineAt: event.deadlineAt
          }
        } : prev);
      },
      [`/topic/game/${gameId}/closed`]: (event) => {
        syncClock(event.serverNow);
        setSnapshot((prev) => prev ? {
          ...prev,
          state: 'QUESTION_CLOSED',
          correctIndex: event.correctIndex,
          optionCounts: event.optionCounts || null,
          answeredCount: event.answeredCount,
          playerCount: event.playerCount
        } : prev);
      },
      [`/topic/game/${gameId}/leaderboard`]: (event) => {
        syncClock(event.serverNow);
        setSnapshot((prev) => prev ? {
          ...prev,
          state: event.state,
          playerCount: event.totalPlayers,
          topLeaderboard: event.topEntries
        } : prev);
      }
    };

    if (role === 'player') {
      subs['/user/queue/me'] = (event) => {
        syncClock(event.serverNow);
        if (event.type === 'ANSWER_ACK') {
          setAckInfo(event);
          if (event.status === 'ACCEPTED') {
            setSnapshot((prev) => prev ? {
              ...prev,
              alreadyAnswered: true,
              myAnswer: {
                questionId: event.questionId,
                selectedOption: event.selectedOption,
                correct: null,
                pointsAwarded: null
              }
            } : prev);
          }
        } else if (event.type === 'PERSONAL_RESULT') {
          setPersonalResult(event);
          setSnapshot((prev) => prev ? {
            ...prev,
            myScore: event.totalScore,
            myRank: event.rank,
            myStreak: event.streak ?? prev.myStreak,
            myBestStreak: Math.max(prev.myBestStreak || 0, event.streak || 0),
            playerCount: event.totalPlayers,
            myAnswer: event.selectedOption != null ? {
              questionId: event.questionId,
              selectedOption: event.selectedOption,
              correct: event.correct,
              pointsAwarded: event.pointsAwarded
            } : prev.myAnswer
          } : prev);
        } else if (event.type === 'PERSONAL_FINAL') {
          setSnapshot((prev) => prev ? {
            ...prev,
            state: 'FINISHED',
            myScore: event.totalScore,
            myRank: event.rank,
            myBestStreak: event.streak ?? prev.myBestStreak,
            playerCount: event.totalPlayers
          } : prev);
        }
      };
    }
    return subs;
  }, [gameId, role, syncClock]);

  const enabled = Boolean(gameId) && (role === 'host' || Boolean(session?.reconnectToken));
  const { status: connectionStatus, publish } = useStomp({
    enabled,
    connectHeaders,
    subscriptions,
    onReconnect: fetchSnapshot
  });

  const submitAnswer = useCallback((questionId, selectedOption) => {
    if (!session?.playerId || !questionId) return false;
    return publish('/app/answer', {
      gameId,
      questionId,
      playerId: session.playerId,
      reconnectToken: session.reconnectToken,
      selectedOption
    });
  }, [gameId, session?.playerId, session?.reconnectToken, publish]);

  return {
    snapshot,
    setSnapshot,
    applySnapshot,
    loading,
    error,
    errorCode,
    setError,
    connectionStatus,
    ackInfo,
    personalResult,
    getRemainingMs,
    submitAnswer,
    refreshSnapshot: fetchSnapshot
  };
}

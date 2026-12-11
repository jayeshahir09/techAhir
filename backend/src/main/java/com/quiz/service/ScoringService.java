package com.quiz.service;

import org.springframework.stereotype.Service;

@Service
public class ScoringService {

    public static final int BASE_POINTS = 500;
    public static final int SPEED_BONUS_MAX = 500;

    /**
     * Computes server-authoritative points for an answer.
     * Wrong answers score 0. Correct answers score 500 base + up to 500 speed bonus
     * based on remaining time computed strictly from server receive time.
     */
    public int calculatePoints(boolean correct, long questionDurationMs, long deadlineAtMs, long receivedAtMs) {
        if (!correct || questionDurationMs <= 0) {
            return 0;
        }
        long remainingMs = Math.max(0L, Math.min(questionDurationMs, deadlineAtMs - receivedAtMs));
        long speedBonus = Math.round((double) SPEED_BONUS_MAX * remainingMs / questionDurationMs);
        return (int) (BASE_POINTS + speedBonus);
    }

    public long calculateRemainingMs(long questionDurationMs, long deadlineAtMs, long receivedAtMs) {
        if (questionDurationMs <= 0) {
            return 0L;
        }
        return Math.max(0L, Math.min(questionDurationMs, deadlineAtMs - receivedAtMs));
    }
}

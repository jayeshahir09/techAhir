package com.quiz.dto;

import java.util.List;

/**
 * Broadcast once when a question opens. Never includes correctIndex.
 */
public record QuestionBroadcastEvent(
        String type,
        String gameId,
        String questionId,
        int questionIndex,
        int totalQuestions,
        String text,
        List<String> options,
        long durationMs,
        long questionStartedAt,
        long deadlineAt,
        long serverNow
) {
    public static QuestionBroadcastEvent of(
            String gameId,
            String questionId,
            int questionIndex,
            int totalQuestions,
            String text,
            List<String> options,
            long durationMs,
            long questionStartedAt,
            long deadlineAt,
            long serverNow
    ) {
        return new QuestionBroadcastEvent(
                "QUESTION_OPEN",
                gameId,
                questionId,
                questionIndex,
                totalQuestions,
                text,
                options,
                durationMs,
                questionStartedAt,
                deadlineAt,
                serverNow
        );
    }
}

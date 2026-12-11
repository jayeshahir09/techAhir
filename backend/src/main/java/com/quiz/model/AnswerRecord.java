package com.quiz.model;

public record AnswerRecord(
        String gameId,
        String questionId,
        String playerId,
        int selectedOption,
        boolean correct,
        int pointsAwarded,
        long receivedAtMs,
        long remainingMs,
        long responseTimeMs
) {
}

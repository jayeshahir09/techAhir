package com.quiz.dto;

import com.quiz.model.AnswerStatus;

public record PersonalQueueEvent(
        String type,
        String gameId,
        String questionId,
        AnswerStatus status,
        String message,
        Integer selectedOption,
        Boolean correct,
        Integer correctIndex,
        int pointsAwarded,
        int totalScore,
        Integer rank,
        Integer streak,
        int totalPlayers,
        long serverNow
) {
    public static PersonalQueueEvent ack(
            String gameId,
            String questionId,
            AnswerStatus status,
            String message,
            Integer selectedOption,
            int totalScore,
            int totalPlayers,
            long serverNow
    ) {
        return new PersonalQueueEvent(
                "ANSWER_ACK",
                gameId,
                questionId,
                status,
                message,
                selectedOption,
                null,
                null,
                0,
                totalScore,
                null,
                null,
                totalPlayers,
                serverNow
        );
    }

    public static PersonalQueueEvent questionResult(
            String gameId,
            String questionId,
            Integer selectedOption,
            boolean correct,
            int correctIndex,
            int pointsAwarded,
            int totalScore,
            int rank,
            int streak,
            int totalPlayers,
            long serverNow
    ) {
        return new PersonalQueueEvent(
                "PERSONAL_RESULT",
                gameId,
                questionId,
                null,
                correct ? "Correct answer!" : (selectedOption == null ? "No answer submitted" : "Incorrect answer"),
                selectedOption,
                correct,
                correctIndex,
                pointsAwarded,
                totalScore,
                rank,
                streak,
                totalPlayers,
                serverNow
        );
    }

    public static PersonalQueueEvent finalSummary(
            String gameId,
            int totalScore,
            int rank,
            int streak,
            int totalPlayers,
            long serverNow
    ) {
        return new PersonalQueueEvent(
                "PERSONAL_FINAL",
                gameId,
                null,
                null,
                "Game finished",
                null,
                null,
                null,
                0,
                totalScore,
                rank,
                streak,
                totalPlayers,
                serverNow
        );
    }
}

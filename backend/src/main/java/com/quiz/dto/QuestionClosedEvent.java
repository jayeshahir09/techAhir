package com.quiz.dto;

import java.util.List;

public record QuestionClosedEvent(
        String type,
        String gameId,
        String questionId,
        int questionIndex,
        int totalQuestions,
        int correctIndex,
        boolean hasNextQuestion,
        int answeredCount,
        int playerCount,
        List<Integer> optionCounts,
        long serverNow
) {
    public static QuestionClosedEvent of(
            String gameId,
            String questionId,
            int questionIndex,
            int totalQuestions,
            int correctIndex,
            boolean hasNextQuestion,
            int answeredCount,
            int playerCount,
            List<Integer> optionCounts,
            long serverNow
    ) {
        return new QuestionClosedEvent(
                "QUESTION_CLOSED",
                gameId,
                questionId,
                questionIndex,
                totalQuestions,
                correctIndex,
                hasNextQuestion,
                answeredCount,
                playerCount,
                optionCounts,
                serverNow
        );
    }
}

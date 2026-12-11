package com.quiz.dto;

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
                serverNow
        );
    }
}

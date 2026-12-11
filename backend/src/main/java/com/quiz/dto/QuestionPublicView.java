package com.quiz.dto;

import java.util.List;

public record QuestionPublicView(
        String questionId,
        int questionIndex,
        int totalQuestions,
        String text,
        List<String> options,
        long durationMs,
        long questionStartedAt,
        long deadlineAt
) {
}

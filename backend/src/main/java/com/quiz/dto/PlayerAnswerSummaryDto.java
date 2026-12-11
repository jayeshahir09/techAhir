package com.quiz.dto;

public record PlayerAnswerSummaryDto(
        String questionId,
        int selectedOption,
        Boolean correct,
        Integer pointsAwarded
) {
}

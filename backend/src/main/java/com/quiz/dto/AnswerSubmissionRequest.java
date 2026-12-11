package com.quiz.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record AnswerSubmissionRequest(
        @NotBlank(message = "gameId is required")
        String gameId,

        @NotBlank(message = "questionId is required")
        String questionId,

        @NotBlank(message = "playerId is required")
        String playerId,

        String reconnectToken,

        @Min(value = 0, message = "selectedOption must be between 0 and 3")
        @Max(value = 3, message = "selectedOption must be between 0 and 3")
        int selectedOption
) {
}

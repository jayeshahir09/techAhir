package com.quiz.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateGameRequest(
        @NotBlank(message = "Game title is required")
        @Size(max = 100, message = "Game title must be at most 100 characters")
        String title,

        @NotEmpty(message = "At least one question is required")
        @Size(max = 50, message = "Maximum 50 questions per game")
        List<@Valid QuestionInput> questions
) {
}

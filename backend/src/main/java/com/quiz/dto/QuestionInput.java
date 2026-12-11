package com.quiz.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record QuestionInput(
        @NotBlank(message = "Question text is required")
        @Size(max = 300, message = "Question text must be at most 300 characters")
        String text,

        @NotNull(message = "Options are required")
        @Size(min = 4, max = 4, message = "Exactly 4 options are required")
        List<@NotBlank(message = "Option text cannot be blank") @Size(max = 120, message = "Option text too long") String> options,

        @Min(value = 0, message = "correctIndex must be between 0 and 3")
        @Max(value = 3, message = "correctIndex must be between 0 and 3")
        int correctIndex,

        @Min(value = 3, message = "Time limit must be at least 3 seconds")
        @Max(value = 120, message = "Time limit must be at most 120 seconds")
        Integer timeLimitSeconds
) {
}

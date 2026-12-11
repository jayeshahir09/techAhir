package com.quiz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record JoinGameRequest(
        @NotBlank(message = "Join code is required")
        @Pattern(regexp = "^[A-Za-z0-9]{6}$", message = "Join code must be 6 alphanumeric characters")
        String joinCode,

        @NotBlank(message = "Nickname is required")
        @Size(min = 1, max = 24, message = "Nickname must be between 1 and 24 characters")
        String nickname
) {
}

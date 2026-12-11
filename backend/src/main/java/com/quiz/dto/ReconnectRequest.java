package com.quiz.dto;

import jakarta.validation.constraints.NotBlank;

public record ReconnectRequest(
        String gameId,

        @NotBlank(message = "Reconnect token is required")
        String reconnectToken
) {
}

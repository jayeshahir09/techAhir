package com.quiz.dto;

import com.quiz.model.GameState;

public record CreateGameResponse(
        String gameId,
        String joinCode,
        String title,
        String hostSecret,
        int questionCount,
        GameState state,
        long serverNow
) {
}

package com.quiz.dto;

public record JoinGameResponse(
        String gameId,
        String joinCode,
        String title,
        String playerId,
        String reconnectToken,
        String nickname,
        GameStateSnapshot snapshot
) {
}

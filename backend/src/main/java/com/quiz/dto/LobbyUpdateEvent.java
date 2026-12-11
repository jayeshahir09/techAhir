package com.quiz.dto;

import com.quiz.model.GameState;

public record LobbyUpdateEvent(
        String type,
        String gameId,
        GameState state,
        int playerCount,
        int answeredCount,
        long serverNow
) {
    public static LobbyUpdateEvent of(String gameId, GameState state, int playerCount, int answeredCount, long serverNow) {
        return new LobbyUpdateEvent("LOBBY_UPDATE", gameId, state, playerCount, answeredCount, serverNow);
    }
}

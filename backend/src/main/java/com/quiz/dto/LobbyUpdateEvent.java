package com.quiz.dto;

import com.quiz.model.GameState;

import java.util.List;

public record LobbyUpdateEvent(
        String type,
        String gameId,
        GameState state,
        int playerCount,
        int answeredCount,
        List<String> recentPlayers,
        long serverNow
) {
    public static LobbyUpdateEvent of(
            String gameId,
            GameState state,
            int playerCount,
            int answeredCount,
            List<String> recentPlayers,
            long serverNow
    ) {
        return new LobbyUpdateEvent("LOBBY_UPDATE", gameId, state, playerCount, answeredCount, recentPlayers, serverNow);
    }
}

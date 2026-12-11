package com.quiz.dto;

import com.quiz.model.GameState;

import java.util.List;

public record LeaderboardBroadcastEvent(
        String type,
        String gameId,
        GameState state,
        int totalPlayers,
        List<LeaderboardEntryDto> topEntries,
        long serverNow
) {
    public static LeaderboardBroadcastEvent of(
            String gameId,
            GameState state,
            int totalPlayers,
            List<LeaderboardEntryDto> topEntries,
            long serverNow
    ) {
        return new LeaderboardBroadcastEvent("LEADERBOARD", gameId, state, totalPlayers, topEntries, serverNow);
    }
}

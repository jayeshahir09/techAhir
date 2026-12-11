package com.quiz.service;

import com.quiz.dto.LeaderboardEntryDto;
import com.quiz.model.Player;

import java.util.List;
import java.util.Map;

/**
 * Leaderboard abstraction so an in-memory sorted structure
 * can be replaced by Redis Sorted Sets (ZINCRBY / ZREVRANGE / ZREVRANK).
 */
public interface ScoreboardService {

    record LeaderboardSnapshot(
            List<LeaderboardEntryDto> topEntries,
            Map<String, Integer> rankByPlayerId,
            int totalPlayers
    ) {
    }

    void registerPlayer(String gameId, Player player);

    void updatePlayerScore(String gameId, Player player);

    List<LeaderboardEntryDto> getTopN(String gameId, int limit);

    Integer getRank(String gameId, String playerId);

    LeaderboardSnapshot snapshot(String gameId, int topLimit);

    void removeGame(String gameId);
}

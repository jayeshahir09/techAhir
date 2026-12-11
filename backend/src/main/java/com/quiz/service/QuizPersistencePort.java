package com.quiz.service;

import com.quiz.dto.GameHistoryItemDto;
import com.quiz.dto.GameStateSnapshot;
import com.quiz.model.AnswerRecord;
import com.quiz.model.Game;
import com.quiz.model.GameState;
import com.quiz.model.Player;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persistence boundary for durable storage (PostgreSQL) while keeping live
 * 10-second gameplay strictly in-memory for sub-millisecond latency.
 */
public interface QuizPersistencePort {

    QuizPersistencePort NO_OP = new QuizPersistencePort() {
        @Override public void persistGameCreated(Game game) {}
        @Override public void persistPlayerJoined(String gameId, Player player) {}
        @Override public void persistRoundClosed(String gameId, List<AnswerRecord> roundAnswers, List<Player> players) {}
        @Override public void persistGameFinished(String gameId, GameState state, long finishedAtMs, List<Player> players, Map<String, Integer> rankByPlayerId) {}
        @Override public void persistGameState(String gameId, GameState state) {}
        @Override public Optional<GameStateSnapshot> findFinishedSnapshot(String gameId, String playerId, int topN, long serverNow) { return Optional.empty(); }
        @Override public List<GameHistoryItemDto> findRecentGames(int topN) { return List.of(); }
    };

    void persistGameCreated(Game game);

    void persistPlayerJoined(String gameId, Player player);

    void persistRoundClosed(String gameId, List<AnswerRecord> roundAnswers, List<Player> players);

    void persistGameFinished(String gameId, GameState state, long finishedAtMs, List<Player> players, Map<String, Integer> rankByPlayerId);

    void persistGameState(String gameId, GameState state);

    Optional<GameStateSnapshot> findFinishedSnapshot(String gameId, String playerId, int topN, long serverNow);

    List<GameHistoryItemDto> findRecentGames(int topN);
}

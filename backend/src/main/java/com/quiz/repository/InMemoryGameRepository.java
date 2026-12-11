package com.quiz.repository;

import com.quiz.model.Game;
import com.quiz.model.GameState;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryGameRepository implements GameRepository {

    private static final int MAX_RETAINED_GAMES = 500;

    private final ConcurrentHashMap<String, Game> gamesById = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> gameIdByJoinCode = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> gameIdByReconnectToken = new ConcurrentHashMap<>();

    @Override
    public Game save(Game game) {
        if (gamesById.size() >= MAX_RETAINED_GAMES) {
            evictOldestFinishedGame();
        }
        gamesById.put(game.getId(), game);
        gameIdByJoinCode.put(normalizeJoinCode(game.getJoinCode()), game.getId());
        return game;
    }

    @Override
    public Optional<Game> findById(String gameId) {
        if (gameId == null || gameId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(gamesById.get(gameId));
    }

    @Override
    public Optional<Game> findByJoinCode(String joinCode) {
        if (joinCode == null || joinCode.isBlank()) {
            return Optional.empty();
        }
        String gameId = gameIdByJoinCode.get(normalizeJoinCode(joinCode));
        return gameId == null ? Optional.empty() : findById(gameId);
    }

    @Override
    public Optional<Game> findByReconnectToken(String reconnectToken) {
        if (reconnectToken == null || reconnectToken.isBlank()) {
            return Optional.empty();
        }
        String gameId = gameIdByReconnectToken.get(reconnectToken);
        return gameId == null ? Optional.empty() : findById(gameId);
    }

    @Override
    public void indexReconnectToken(String reconnectToken, String gameId) {
        gameIdByReconnectToken.put(reconnectToken, gameId);
    }

    @Override
    public boolean existsByJoinCode(String joinCode) {
        return joinCode != null && gameIdByJoinCode.containsKey(normalizeJoinCode(joinCode));
    }

    private void evictOldestFinishedGame() {
        gamesById.values().stream()
                .filter(g -> g.getState() == GameState.FINISHED)
                .min(Comparator.comparingLong(Game::getCreatedAtMs))
                .ifPresent(oldest -> {
                    gamesById.remove(oldest.getId());
                    gameIdByJoinCode.remove(normalizeJoinCode(oldest.getJoinCode()));
                    for (String token : oldest.getPlayerIdByReconnectToken().keySet()) {
                        gameIdByReconnectToken.remove(token);
                    }
                });
    }

    private String normalizeJoinCode(String joinCode) {
        return joinCode.trim().toUpperCase(Locale.ROOT);
    }
}

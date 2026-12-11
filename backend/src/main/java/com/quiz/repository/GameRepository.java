package com.quiz.repository;

import com.quiz.model.Game;

import java.util.Optional;

/**
 * Storage abstraction for quiz games so an in-memory implementation
 * can be swapped with Redis or another distributed store without changing services.
 */
public interface GameRepository {

    Game save(Game game);

    Optional<Game> findById(String gameId);

    Optional<Game> findByJoinCode(String joinCode);

    Optional<Game> findByReconnectToken(String reconnectToken);

    void indexReconnectToken(String reconnectToken, String gameId);

    boolean existsByJoinCode(String joinCode);
}

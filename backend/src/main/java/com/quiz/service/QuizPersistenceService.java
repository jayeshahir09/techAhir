package com.quiz.service;

import com.quiz.dto.GameHistoryItemDto;
import com.quiz.dto.GameStateSnapshot;
import com.quiz.dto.LeaderboardEntryDto;
import com.quiz.model.AnswerRecord;
import com.quiz.model.Game;
import com.quiz.model.GameState;
import com.quiz.model.Player;
import com.quiz.model.Question;
import com.quiz.persistence.entity.AnswerEntity;
import com.quiz.persistence.entity.GameEntity;
import com.quiz.persistence.entity.PlayerEntity;
import com.quiz.persistence.entity.QuestionEntity;
import com.quiz.persistence.repo.AnswerEntityRepository;
import com.quiz.persistence.repo.GameEntityRepository;
import com.quiz.persistence.repo.PlayerEntityRepository;
import com.quiz.persistence.repo.QuestionEntityRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Asynchronous write-behind PostgreSQL persistence service.
 * Live gameplay runs 100% in memory; durable game metadata, players,
 * round answers, and final standings flush sequentially on a background thread.
 */
@Service
public class QuizPersistenceService implements QuizPersistencePort {

    private static final Logger log = LoggerFactory.getLogger(QuizPersistenceService.class);

    private final GameEntityRepository gameRepo;
    private final QuestionEntityRepository questionRepo;
    private final PlayerEntityRepository playerRepo;
    private final AnswerEntityRepository answerRepo;
    private final TransactionTemplate txTemplate;
    private final ExecutorService dbExecutor;

    public QuizPersistenceService(
            GameEntityRepository gameRepo,
            QuestionEntityRepository questionRepo,
            PlayerEntityRepository playerRepo,
            AnswerEntityRepository answerRepo,
            TransactionTemplate txTemplate
    ) {
        this.gameRepo = gameRepo;
        this.questionRepo = questionRepo;
        this.playerRepo = playerRepo;
        this.answerRepo = answerRepo;
        this.txTemplate = txTemplate;
        this.dbExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "quiz-db-writer");
            t.setDaemon(true);
            return t;
        });
    }

    @PreDestroy
    public void shutdown() {
        dbExecutor.shutdown();
    }

    @Override
    public void persistGameCreated(Game game) {
        GameEntity gameEntity = new GameEntity(
                game.getId(),
                game.getJoinCode(),
                game.getTitle(),
                game.getState(),
                game.getQuestions().size(),
                game.getCreatedAtMs()
        );
        List<QuestionEntity> questionEntities = new ArrayList<>(game.getQuestions().size());
        for (Question q : game.getQuestions()) {
            List<String> opts = q.options();
            questionEntities.add(new QuestionEntity(
                    q.id(),
                    game.getId(),
                    q.index(),
                    q.text(),
                    opts.get(0),
                    opts.get(1),
                    opts.get(2),
                    opts.get(3),
                    q.correctIndex(),
                    q.durationMs()
            ));
        }
        submitAsync("persistGameCreated", () -> {
            gameRepo.save(gameEntity);
            questionRepo.saveAll(questionEntities);
        });
    }

    @Override
    public void persistPlayerJoined(String gameId, Player player) {
        PlayerEntity entity = new PlayerEntity(
                player.getId(),
                gameId,
                player.getNickname(),
                player.getScore(),
                null,
                player.getJoinedAtMs()
        );
        submitAsync("persistPlayerJoined", () -> playerRepo.save(entity));
    }

    @Override
    public void persistRoundClosed(String gameId, List<AnswerRecord> roundAnswers, List<Player> players) {
        List<AnswerEntity> answerEntities = new ArrayList<>(roundAnswers.size());
        for (AnswerRecord rec : roundAnswers) {
            answerEntities.add(new AnswerEntity(
                    Game.answerKey(rec.gameId(), rec.questionId(), rec.playerId()),
                    rec.gameId(),
                    rec.questionId(),
                    rec.playerId(),
                    rec.selectedOption(),
                    rec.correct(),
                    rec.pointsAwarded(),
                    rec.receivedAtMs(),
                    rec.responseTimeMs()
            ));
        }

        List<PlayerEntity> playerEntities = new ArrayList<>(players.size());
        for (Player p : players) {
            playerEntities.add(new PlayerEntity(
                    p.getId(),
                    gameId,
                    p.getNickname(),
                    p.getScore(),
                    null,
                    p.getJoinedAtMs()
            ));
        }

        submitAsync("persistRoundClosed", () -> {
            if (!answerEntities.isEmpty()) {
                answerRepo.saveAll(answerEntities);
            }
            if (!playerEntities.isEmpty()) {
                playerRepo.saveAll(playerEntities);
            }
            gameRepo.findById(gameId).ifPresent(entity -> {
                entity.setState(GameState.QUESTION_CLOSED);
                gameRepo.save(entity);
            });
        });
    }

    @Override
    public void persistGameFinished(
            String gameId,
            GameState state,
            long finishedAtMs,
            List<Player> players,
            Map<String, Integer> rankByPlayerId
    ) {
        List<PlayerEntity> playerEntities = new ArrayList<>(players.size());
        for (Player p : players) {
            playerEntities.add(new PlayerEntity(
                    p.getId(),
                    gameId,
                    p.getNickname(),
                    p.getScore(),
                    rankByPlayerId.get(p.getId()),
                    p.getJoinedAtMs()
            ));
        }

        submitAsync("persistGameFinished", () -> {
            if (!playerEntities.isEmpty()) {
                playerRepo.saveAll(playerEntities);
            }
            gameRepo.findById(gameId).ifPresent(entity -> {
                entity.setState(state);
                entity.setFinishedAtMs(finishedAtMs);
                gameRepo.save(entity);
            });
        });
    }

    @Override
    public void persistGameState(String gameId, GameState state) {
        submitAsync("persistGameState", () -> gameRepo.findById(gameId).ifPresent(entity -> {
            entity.setState(state);
            gameRepo.save(entity);
        }));
    }

    @Override
    public Optional<GameStateSnapshot> findFinishedSnapshot(String gameId, String playerId, int topN, long serverNow) {
        return gameRepo.findById(gameId)
                .filter(g -> g.getState() == GameState.FINISHED)
                .map(game -> {
                    List<PlayerEntity> allPlayers = playerRepo.findByGameIdOrderByScoreDescJoinedAtMsAsc(gameId);
                    List<LeaderboardEntryDto> top = new ArrayList<>(Math.min(topN, allPlayers.size()));
                    Integer myScore = null;
                    Integer myRank = null;
                    String nickname = null;

                    for (int i = 0; i < allPlayers.size(); i++) {
                        PlayerEntity pe = allPlayers.get(i);
                        int rank = pe.getFinalRank() != null ? pe.getFinalRank() : (i + 1);
                        if (i < topN) {
                            top.add(new LeaderboardEntryDto(rank, pe.getId(), pe.getNickname(), pe.getScore()));
                        }
                        if (playerId != null && playerId.equals(pe.getId())) {
                            myScore = pe.getScore();
                            myRank = rank;
                            nickname = pe.getNickname();
                        }
                    }

                    return new GameStateSnapshot(
                            game.getId(),
                            game.getJoinCode(),
                            game.getTitle(),
                            game.getState(),
                            game.getTotalQuestions(),
                            game.getTotalQuestions() - 1,
                            allPlayers.size(),
                            0,
                            null,
                            null,
                            null,
                            List.copyOf(top),
                            List.of(),
                            myScore != null ? playerId : null,
                            nickname,
                            myScore,
                            myRank,
                            null,
                            null,
                            false,
                            null,
                            serverNow
                    );
                });
    }

    @Override
    public List<GameHistoryItemDto> findRecentGames(int topN) {
        List<GameEntity> recent = gameRepo.findTop20ByOrderByCreatedAtMsDesc();
        List<GameHistoryItemDto> result = new ArrayList<>(recent.size());
        for (GameEntity g : recent) {
            List<PlayerEntity> topPlayers = playerRepo.findTop10ByGameIdOrderByScoreDescFinalRankAscJoinedAtMsAsc(g.getId());
            List<LeaderboardEntryDto> lb = new ArrayList<>(Math.min(topN, topPlayers.size()));
            for (int i = 0; i < topPlayers.size() && i < topN; i++) {
                PlayerEntity pe = topPlayers.get(i);
                int rank = pe.getFinalRank() != null ? pe.getFinalRank() : (i + 1);
                lb.add(new LeaderboardEntryDto(rank, pe.getId(), pe.getNickname(), pe.getScore()));
            }
            result.add(new GameHistoryItemDto(
                    g.getId(),
                    g.getJoinCode(),
                    g.getTitle(),
                    g.getState(),
                    g.getTotalQuestions(),
                    g.getCreatedAtMs(),
                    g.getFinishedAtMs(),
                    List.copyOf(lb)
            ));
        }
        return List.copyOf(result);
    }

    private void submitAsync(String taskName, Runnable action) {
        dbExecutor.submit(() -> {
            try {
                txTemplate.executeWithoutResult(status -> action.run());
            } catch (Exception ex) {
                log.warn("Async DB task '{}' failed: {}", taskName, ex.getMessage());
            }
        });
    }
}

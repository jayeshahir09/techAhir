package com.quiz.service;

import com.quiz.config.QuizProperties;
import com.quiz.dto.AnswerSubmissionRequest;
import com.quiz.dto.CreateGameRequest;
import com.quiz.dto.CreateGameResponse;
import com.quiz.dto.JoinGameRequest;
import com.quiz.dto.JoinGameResponse;
import com.quiz.dto.QuestionInput;
import com.quiz.model.AnswerStatus;
import com.quiz.repository.InMemoryGameRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimerVsAnswerRaceTest {

    @Test
    void concurrentTimerCloseAndLastMillisecondAnswersStayLinearizable() throws Exception {
        QuizProperties properties = new QuizProperties();
        properties.setQuestionDurationMs(10_000L);
        properties.setAnswerGraceMs(300L);
        properties.setRateLimitPerSecond(100);

        Clock fixedClock = Clock.fixed(Instant.ofEpochMilli(1_700_000_000_000L), ZoneOffset.UTC);
        InMemoryGameRepository repository = new InMemoryGameRepository();
        LeaderboardService leaderboardService = new LeaderboardService();
        ScoringService scoringService = new ScoringService();
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
        SimpMessagingTemplate messaging = new SimpMessagingTemplate((message, timeout) -> true);
        ExecutorService pool = Executors.newFixedThreadPool(16);

        try {
            QuestionTimerService timerService = new QuestionTimerService(scheduler);
            PlayerSessionService sessionService = new PlayerSessionService(repository, leaderboardService, messaging, properties, fixedClock);
            GameService gameService = new GameService(repository, scoringService, leaderboardService, timerService, sessionService, messaging, properties, fixedClock);

            for (int round = 0; round < 25; round++) {
                CreateGameResponse created = gameService.createGame(new CreateGameRequest(
                        "Race Round " + round,
                        List.of(new QuestionInput("1+1?", List.of("1", "2", "3", "4"), 1, 10))
                ));
                List<JoinGameResponse> players = new ArrayList<>();
                for (int i = 0; i < 20; i++) {
                    players.add(sessionService.joinGame(new JoinGameRequest(created.joinCode(), "p" + i)));
                }
                var snap = gameService.startGame(created.gameId(), created.hostSecret());
                String qId = snap.currentQuestion().questionId();

                CountDownLatch gate = new CountDownLatch(1);
                List<Future<GameService.AnswerOutcome>> outcomes = new ArrayList<>();
                for (JoinGameResponse p : players) {
                    outcomes.add(pool.submit(() -> {
                        gate.await();
                        return gameService.submitAnswer(
                                new AnswerSubmissionRequest(created.gameId(), qId, p.playerId(), p.reconnectToken(), 1),
                                p.playerId()
                        );
                    }));
                }
                Future<?> closer = pool.submit(() -> {
                    gate.await();
                    gameService.closeQuestionIfOpen(created.gameId(), 0);
                    return null;
                });

                gate.countDown();
                closer.get();

                int acceptedCount = 0;
                for (Future<GameService.AnswerOutcome> f : outcomes) {
                    if (f.get().status() == AnswerStatus.ACCEPTED) {
                        acceptedCount++;
                    }
                }

                // Leaderboard total and Game answered count must match acceptedCount with zero lost/phantom updates
                var game = repository.findById(created.gameId()).orElseThrow();
                assertEquals(acceptedCount, game.getCurrentQuestionAnsweredCount().get());
                int totalPointsInPlayers = game.getPlayersById().values().stream()
                        .mapToInt(p -> p.getScore())
                        .sum();
                int totalPointsInLeaderboard = leaderboardService.getTopN(created.gameId(), 20).stream()
                        .mapToInt(e -> e.score())
                        .sum();
                assertEquals(totalPointsInPlayers, totalPointsInLeaderboard);
                assertEquals(acceptedCount * 1000, totalPointsInLeaderboard);
            }
        } finally {
            pool.shutdownNow();
            scheduler.shutdownNow();
        }
    }
}

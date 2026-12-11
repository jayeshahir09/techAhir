package com.quiz.service;

import com.quiz.config.QuizProperties;
import com.quiz.dto.AnswerSubmissionRequest;
import com.quiz.dto.CreateGameRequest;
import com.quiz.dto.CreateGameResponse;
import com.quiz.dto.GameStateSnapshot;
import com.quiz.dto.JoinGameRequest;
import com.quiz.dto.JoinGameResponse;
import com.quiz.dto.QuestionInput;
import com.quiz.model.AnswerStatus;
import com.quiz.model.GameState;
import com.quiz.repository.InMemoryGameRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EdgeCaseAndSecurityTest {

    @Test
    void handlesZeroAndOnePlayerGamesMidGameEndAndLateJoiners() {
        QuizProperties properties = new QuizProperties();
        properties.setRateLimitPerSecond(5);

        Clock fixedClock = Clock.fixed(Instant.ofEpochMilli(1_700_000_000_000L), ZoneOffset.UTC);
        InMemoryGameRepository repository = new InMemoryGameRepository();
        LeaderboardService leaderboardService = new LeaderboardService();
        ScoringService scoringService = new ScoringService();
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
        SimpMessagingTemplate messaging = new SimpMessagingTemplate((message, timeout) -> true);

        try {
            QuestionTimerService timerService = new QuestionTimerService(scheduler);
            PlayerSessionService sessionService = new PlayerSessionService(repository, leaderboardService, messaging, properties, fixedClock);
            GameService gameService = new GameService(repository, scoringService, leaderboardService, timerService, sessionService, messaging, properties, fixedClock);

            // 1. Game with 0 players completes cleanly
            CreateGameResponse zeroGame = gameService.createGame(new CreateGameRequest(
                    "Zero Players",
                    List.of(new QuestionInput("Q1?", List.of("A", "B", "C", "D"), 0, 10))
            ));
            gameService.startGame(zeroGame.gameId(), zeroGame.hostSecret());
            gameService.closeQuestionIfOpen(zeroGame.gameId(), 0);
            GameStateSnapshot zeroFinished = gameService.nextQuestion(zeroGame.gameId(), zeroGame.hostSecret());
            assertEquals(GameState.FINISHED, zeroFinished.state());
            assertEquals(0, zeroFinished.playerCount());

            // 2. Game with 1 player + mid-game end cancels timer
            CreateGameResponse oneGame = gameService.createGame(new CreateGameRequest(
                    "One Player",
                    List.of(
                            new QuestionInput("Q1?", List.of("A", "B", "C", "D"), 0, 10),
                            new QuestionInput("Q2?", List.of("A", "B", "C", "D"), 1, 10)
                    )
            ));
            JoinGameResponse solo = sessionService.joinGame(new JoinGameRequest(oneGame.joinCode(), "Solo"));
            var q1 = gameService.startGame(oneGame.gameId(), oneGame.hostSecret());
            assertNotNull(repository.findById(oneGame.gameId()).orElseThrow().getPendingCloseFuture());

            // Late joiner joins while Q1 is open -> gets snapshot without correctIndex
            JoinGameResponse lateJoiner = sessionService.joinGame(new JoinGameRequest(oneGame.joinCode(), "LateJoiner"));
            assertEquals(GameState.QUESTION_OPEN, lateJoiner.snapshot().state());
            assertNull(lateJoiner.snapshot().correctIndex());
            assertNotNull(lateJoiner.snapshot().currentQuestion());

            // End game mid-question -> cancels pending timer cleanly
            GameStateSnapshot ended = gameService.endGame(oneGame.gameId(), oneGame.hostSecret());
            assertEquals(GameState.FINISHED, ended.state());
            assertTrue(repository.findById(oneGame.gameId()).orElseThrow().getPendingCloseFuture() == null
                    || repository.findById(oneGame.gameId()).orElseThrow().getPendingCloseFuture().isCancelled());

            // Submitting after endGame returns TIME_UP
            var afterEnd = gameService.submitAnswer(
                    new AnswerSubmissionRequest(oneGame.gameId(), q1.currentQuestion().questionId(), solo.playerId(), solo.reconnectToken(), 0),
                    solo.playerId()
            );
            assertEquals(AnswerStatus.TIME_UP, afterEnd.status());
        } finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void enforcesRateLimitAndRejectsInvalidOptionsSafely() {
        QuizProperties properties = new QuizProperties();
        properties.setRateLimitPerSecond(5);

        Clock fixedClock = Clock.fixed(Instant.ofEpochMilli(1_700_000_000_000L), ZoneOffset.UTC);
        InMemoryGameRepository repository = new InMemoryGameRepository();
        LeaderboardService leaderboardService = new LeaderboardService();
        ScoringService scoringService = new ScoringService();
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
        SimpMessagingTemplate messaging = new SimpMessagingTemplate((message, timeout) -> true);

        try {
            QuestionTimerService timerService = new QuestionTimerService(scheduler);
            PlayerSessionService sessionService = new PlayerSessionService(repository, leaderboardService, messaging, properties, fixedClock);
            GameService gameService = new GameService(repository, scoringService, leaderboardService, timerService, sessionService, messaging, properties, fixedClock);

            CreateGameResponse created = gameService.createGame(new CreateGameRequest(
                    "Rate Limit Quiz",
                    List.of(new QuestionInput("Q1?", List.of("A", "B", "C", "D"), 0, 10))
            ));
            JoinGameResponse spammer = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "Spammer"));
            var snap = gameService.startGame(created.gameId(), created.hostSecret());
            String qId = snap.currentQuestion().questionId();

            // Invalid option index returns INVALID
            var invalidOpt = gameService.submitAnswer(
                    new AnswerSubmissionRequest(created.gameId(), qId, spammer.playerId(), spammer.reconnectToken(), 99),
                    spammer.playerId()
            );
            assertEquals(AnswerStatus.INVALID, invalidOpt.status());

            // Fire 50 spam attempts with bogus questionId -> first 4 allowed (1 already used above), next 45 RATE_LIMITED
            int rateLimited = 0;
            for (int i = 0; i < 50; i++) {
                var out = gameService.submitAnswer(
                        new AnswerSubmissionRequest(created.gameId(), "bogus_q_" + i, spammer.playerId(), spammer.reconnectToken(), 0),
                        spammer.playerId()
                );
                if (out.status() == AnswerStatus.RATE_LIMITED) {
                    rateLimited++;
                }
            }
            assertEquals(46, rateLimited);
        } finally {
            scheduler.shutdownNow();
        }
    }
}

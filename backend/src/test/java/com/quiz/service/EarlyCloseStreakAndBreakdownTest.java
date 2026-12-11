package com.quiz.service;

import com.quiz.config.QuizProperties;
import com.quiz.dto.AnswerSubmissionRequest;
import com.quiz.dto.CreateGameRequest;
import com.quiz.dto.JoinGameRequest;
import com.quiz.dto.QuestionInput;
import com.quiz.exception.QuizExceptions.IllegalGameStateException;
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
import static org.junit.jupiter.api.Assertions.assertThrows;

class EarlyCloseStreakAndBreakdownTest {

    @Test
    void computesOptionBreakdownTracksStreaksAndSupportsEarlyClose() {
        QuizProperties properties = new QuizProperties();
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

            var created = gameService.createGame(new CreateGameRequest(
                    "Features Quiz",
                    List.of(
                            new QuestionInput("Q1", List.of("A", "B", "C", "D"), 1, 10),
                            new QuestionInput("Q2", List.of("A", "B", "C", "D"), 0, 10)
                    )
            ));

            // Cannot close before opening
            assertThrows(IllegalGameStateException.class,
                    () -> gameService.closeQuestionNow(created.gameId(), created.hostSecret()));

            var p1 = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "P1"));
            var p2 = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "P2"));
            var p3 = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "P3"));

            var q1 = gameService.startGame(created.gameId(), created.hostSecret());
            gameService.submitAnswer(new AnswerSubmissionRequest(created.gameId(), q1.currentQuestion().questionId(), p1.playerId(), p1.reconnectToken(), 1), p1.playerId());
            gameService.submitAnswer(new AnswerSubmissionRequest(created.gameId(), q1.currentQuestion().questionId(), p2.playerId(), p2.reconnectToken(), 1), p2.playerId());
            gameService.submitAnswer(new AnswerSubmissionRequest(created.gameId(), q1.currentQuestion().questionId(), p3.playerId(), p3.reconnectToken(), 0), p3.playerId());

            var closed1 = gameService.closeQuestionNow(created.gameId(), created.hostSecret());
            assertEquals(GameState.QUESTION_CLOSED, closed1.state());
            assertEquals(List.of(1, 2, 0, 0), closed1.optionCounts());

            var p1Snap1 = sessionService.getGameState(created.gameId(), p1.playerId());
            assertEquals(1, p1Snap1.myStreak());
            assertEquals(1, p1Snap1.myBestStreak());

            // Q2: P1 answers right again (streak=2), P2 misses round (streak reset to 0)
            var q2 = gameService.nextQuestion(created.gameId(), created.hostSecret());
            gameService.submitAnswer(new AnswerSubmissionRequest(created.gameId(), q2.currentQuestion().questionId(), p1.playerId(), p1.reconnectToken(), 0), p1.playerId());
            gameService.closeQuestionNow(created.gameId(), created.hostSecret());

            var p1Snap2 = sessionService.getGameState(created.gameId(), p1.playerId());
            var p2Snap2 = sessionService.getGameState(created.gameId(), p2.playerId());
            assertEquals(2, p1Snap2.myStreak());
            assertEquals(2, p1Snap2.myBestStreak());
            assertEquals(0, p2Snap2.myStreak());
            assertEquals(1, p2Snap2.myBestStreak());
        } finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void capsRecentLobbyPlayerNamesAt25() {
        QuizProperties properties = new QuizProperties();
        Clock fixedClock = Clock.fixed(Instant.ofEpochMilli(1_700_000_000_000L), ZoneOffset.UTC);
        InMemoryGameRepository repository = new InMemoryGameRepository();
        LeaderboardService leaderboardService = new LeaderboardService();
        ScoringService scoringService = new ScoringService();
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        SimpMessagingTemplate messaging = new SimpMessagingTemplate((message, timeout) -> true);

        try {
            QuestionTimerService timerService = new QuestionTimerService(scheduler);
            PlayerSessionService sessionService = new PlayerSessionService(repository, leaderboardService, messaging, properties, fixedClock);
            GameService gameService = new GameService(repository, scoringService, leaderboardService, timerService, sessionService, messaging, properties, fixedClock);

            var created = gameService.createGame(new CreateGameRequest(
                    "Cap Quiz",
                    List.of(new QuestionInput("Q1", List.of("A", "B", "C", "D"), 0, 10))
            ));
            for (int i = 0; i < 35; i++) {
                sessionService.joinGame(new JoinGameRequest(created.joinCode(), "Player" + i));
            }
            var snap = sessionService.getGameState(created.gameId(), null);
            assertEquals(35, snap.playerCount());
            assertEquals(25, snap.recentPlayers().size());
        } finally {
            scheduler.shutdownNow();
        }
    }
}

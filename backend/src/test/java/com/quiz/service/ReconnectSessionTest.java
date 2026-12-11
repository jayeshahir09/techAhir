package com.quiz.service;

import com.quiz.config.QuizProperties;
import com.quiz.dto.AnswerSubmissionRequest;
import com.quiz.dto.CreateGameRequest;
import com.quiz.dto.CreateGameResponse;
import com.quiz.dto.GameStateSnapshot;
import com.quiz.dto.JoinGameRequest;
import com.quiz.dto.JoinGameResponse;
import com.quiz.dto.QuestionInput;
import com.quiz.dto.ReconnectRequest;
import com.quiz.exception.QuizExceptions.DuplicateNicknameException;
import com.quiz.exception.QuizExceptions.InvalidReconnectTokenException;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReconnectSessionTest {

    @Test
    void reconnectRestoresScoreRankAndAnsweredStateWithoutLeakingOpenResult() {
        QuizProperties properties = new QuizProperties();
        properties.setQuestionDurationMs(10_000L);
        properties.setAnswerGraceMs(300L);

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
                    "Reconnect Quiz",
                    List.of(
                            new QuestionInput("Q1", List.of("A", "B", "C", "D"), 0, 10),
                            new QuestionInput("Q2", List.of("W", "X", "Y", "Z"), 2, 10)
                    )
            ));

            JoinGameResponse alice = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "Alice"));
            assertThrows(DuplicateNicknameException.class,
                    () -> sessionService.joinGame(new JoinGameRequest(created.joinCode(), "alice")));

            // Open Q1, Alice answers correctly and Q1 closes
            GameStateSnapshot q1Snap = gameService.startGame(created.gameId(), created.hostSecret());
            var q1Outcome = gameService.submitAnswer(
                    new AnswerSubmissionRequest(created.gameId(), q1Snap.currentQuestion().questionId(), alice.playerId(), alice.reconnectToken(), 0),
                    alice.playerId()
            );
            assertEquals(AnswerStatus.ACCEPTED, q1Outcome.status());
            gameService.closeQuestionIfOpen(created.gameId(), 0);

            // Open Q2, Alice answers Q2 and then drops/reconnects mid-question
            GameStateSnapshot q2Snap = gameService.nextQuestion(created.gameId(), created.hostSecret());
            gameService.submitAnswer(
                    new AnswerSubmissionRequest(created.gameId(), q2Snap.currentQuestion().questionId(), alice.playerId(), alice.reconnectToken(), 2),
                    alice.playerId()
            );

            GameStateSnapshot midQ2Reconnect = sessionService.reconnect(new ReconnectRequest(created.gameId(), alice.reconnectToken()));
            assertEquals(GameState.QUESTION_OPEN, midQ2Reconnect.state());
            assertTrue(midQ2Reconnect.alreadyAnswered());
            assertEquals(2, midQ2Reconnect.myAnswer().selectedOption());
            assertNull(midQ2Reconnect.correctIndex(), "Open question must not expose correctIndex");
            assertNull(midQ2Reconnect.myAnswer().correct(), "Open question must not leak correctness");
            assertEquals(1000, midQ2Reconnect.myScore(), "Visible score stays at Q1 committed score while Q2 is open");

            // Close Q2 and reconnect again
            gameService.closeQuestionIfOpen(created.gameId(), 1);
            GameStateSnapshot postQ2Reconnect = sessionService.reconnect(new ReconnectRequest(null, alice.reconnectToken()));
            assertEquals(GameState.QUESTION_CLOSED, postQ2Reconnect.state());
            assertEquals(2000, postQ2Reconnect.myScore());
            assertEquals(1, postQ2Reconnect.myRank());
            assertEquals(2, postQ2Reconnect.correctIndex());
            assertNotNull(postQ2Reconnect.topLeaderboard());
            assertEquals(1, postQ2Reconnect.topLeaderboard().size());

            assertThrows(InvalidReconnectTokenException.class,
                    () -> sessionService.reconnect(new ReconnectRequest(created.gameId(), "bad-token")));
        } finally {
            scheduler.shutdownNow();
        }
    }
}

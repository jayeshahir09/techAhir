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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LateAnswerTest {

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;

        private MutableClock(long initialMillis) {
            this.millis = new AtomicLong(initialMillis);
        }

        void advanceBy(long deltaMs) {
            millis.addAndGet(deltaMs);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }

        @Override
        public long millis() {
            return millis.get();
        }
    }

    @Test
    void acceptsWithinGraceAndRejectsAfterDeadlinePlusGrace() {
        QuizProperties properties = new QuizProperties();
        properties.setQuestionDurationMs(10_000L);
        properties.setAnswerGraceMs(300L);
        properties.setRateLimitPerSecond(10);

        MutableClock clock = new MutableClock(1_700_000_000_000L);
        InMemoryGameRepository repository = new InMemoryGameRepository();
        LeaderboardService leaderboardService = new LeaderboardService();
        ScoringService scoringService = new ScoringService();
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
        SimpMessagingTemplate messaging = new SimpMessagingTemplate((message, timeout) -> true);

        try {
            QuestionTimerService timerService = new QuestionTimerService(scheduler);
            PlayerSessionService sessionService = new PlayerSessionService(repository, leaderboardService, messaging, properties, clock);
            GameService gameService = new GameService(repository, scoringService, leaderboardService, timerService, sessionService, messaging, properties, clock);

            CreateGameResponse created = gameService.createGame(new CreateGameRequest(
                    "Late Answer Test",
                    List.of(new QuestionInput("Capital of France?", List.of("Berlin", "Madrid", "Paris", "Rome"), 2, 10))
            ));
            JoinGameResponse p1 = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "inGrace"));
            JoinGameResponse p2 = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "tooLate"));
            var snapshot = gameService.startGame(created.gameId(), created.hostSecret());
            String questionId = snapshot.currentQuestion().questionId();

            // Advance 10,200ms -> within 300ms grace window
            clock.advanceBy(10_200L);
            var graceOutcome = gameService.submitAnswer(
                    new AnswerSubmissionRequest(created.gameId(), questionId, p1.playerId(), p1.reconnectToken(), 2),
                    p1.playerId()
            );
            assertEquals(AnswerStatus.ACCEPTED, graceOutcome.status());
            assertEquals(500, graceOutcome.pointsAwarded());

            // Advance another 101ms -> 10,301ms total (past 300ms grace)
            clock.advanceBy(101L);
            var lateOutcome = gameService.submitAnswer(
                    new AnswerSubmissionRequest(created.gameId(), questionId, p2.playerId(), p2.reconnectToken(), 2),
                    p2.playerId()
            );
            assertEquals(AnswerStatus.TIME_UP, lateOutcome.status());
            assertEquals(0, lateOutcome.pointsAwarded());

            // Also verify closed question rejects late answers
            gameService.closeQuestionIfOpen(created.gameId(), 0);
            var closedOutcome = gameService.submitAnswer(
                    new AnswerSubmissionRequest(created.gameId(), questionId, p2.playerId(), p2.reconnectToken(), 2),
                    p2.playerId()
            );
            assertEquals(AnswerStatus.TIME_UP, closedOutcome.status());
        } finally {
            scheduler.shutdownNow();
        }
    }
}

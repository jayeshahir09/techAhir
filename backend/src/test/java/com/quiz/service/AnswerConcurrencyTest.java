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
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnswerConcurrencyTest {

    @Test
    void thousandParallelAnswersFromSamePlayerAcceptExactlyOne() throws Exception {
        runConcurrencyScenario(0, true);
        runConcurrencyScenario(5, false);
    }

    private void runConcurrencyScenario(int rateLimitPerSecond, boolean expectAllAlreadyAnswered) throws Exception {
        QuizProperties properties = new QuizProperties();
        properties.setQuestionDurationMs(10_000L);
        properties.setAnswerGraceMs(300L);
        properties.setRateLimitPerSecond(rateLimitPerSecond);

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
                    "Concurrency Test",
                    List.of(new QuestionInput("2 + 2?", List.of("3", "4", "5", "6"), 1, 10))
            ));
            JoinGameResponse joined = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "alice"));
            var snapshot = gameService.startGame(created.gameId(), created.hostSecret());
            String questionId = snapshot.currentQuestion().questionId();

            int threads = 1_000;
            ExecutorService pool = Executors.newCachedThreadPool();
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch startGate = new CountDownLatch(1);
            List<Future<GameService.AnswerOutcome>> futures = new ArrayList<>(threads);

            AnswerSubmissionRequest req = new AnswerSubmissionRequest(
                    created.gameId(),
                    questionId,
                    joined.playerId(),
                    joined.reconnectToken(),
                    1
            );

            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    startGate.await();
                    return gameService.submitAnswer(req, joined.playerId());
                }));
            }

            ready.await();
            startGate.countDown();

            int accepted = 0;
            int alreadyAnswered = 0;
            int rateLimited = 0;
            for (Future<GameService.AnswerOutcome> future : futures) {
                AnswerStatus status = future.get().status();
                if (status == AnswerStatus.ACCEPTED) {
                    accepted++;
                } else if (status == AnswerStatus.ALREADY_ANSWERED) {
                    alreadyAnswered++;
                } else if (status == AnswerStatus.RATE_LIMITED) {
                    rateLimited++;
                }
            }

            pool.shutdown();

            assertEquals(1, accepted, "Exactly one parallel answer must be accepted");
            if (expectAllAlreadyAnswered) {
                assertEquals(threads - 1, alreadyAnswered, "All duplicate attempts must return ALREADY_ANSWERED");
            } else {
                assertEquals(threads - 1, alreadyAnswered + rateLimited, "All non-winning attempts must be blocked");
                assertTrue(alreadyAnswered > 0, "Expected duplicate blocks");
            }
            assertEquals(1000, repository.findById(created.gameId()).orElseThrow().getPlayersById().get(joined.playerId()).getScore());
        } finally {
            scheduler.shutdownNow();
        }
    }
}

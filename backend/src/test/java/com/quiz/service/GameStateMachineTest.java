package com.quiz.service;

import com.quiz.config.QuizProperties;
import com.quiz.dto.CreateGameRequest;
import com.quiz.dto.CreateGameResponse;
import com.quiz.dto.JoinGameRequest;
import com.quiz.dto.QuestionBroadcastEvent;
import com.quiz.dto.QuestionInput;
import com.quiz.exception.QuizExceptions.IllegalGameStateException;
import com.quiz.model.GameState;
import com.quiz.repository.InMemoryGameRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GameStateMachineTest {

    @Test
    void enforcesValidTransitionsAndNeverBroadcastsCorrectAnswerEarly() {
        QuizProperties properties = new QuizProperties();
        Clock fixedClock = Clock.fixed(Instant.ofEpochMilli(1_700_000_000_000L), ZoneOffset.UTC);
        InMemoryGameRepository repository = new InMemoryGameRepository();
        LeaderboardService leaderboardService = new LeaderboardService();
        ScoringService scoringService = new ScoringService();
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);

        List<Object> payloads = new CopyOnWriteArrayList<>();
        SimpMessagingTemplate messaging = new SimpMessagingTemplate(new MessageChannel() {
            @Override
            public boolean send(Message<?> message, long timeout) {
                payloads.add(message.getPayload());
                return true;
            }
        });

        try {
            QuestionTimerService timerService = new QuestionTimerService(scheduler);
            PlayerSessionService sessionService = new PlayerSessionService(repository, leaderboardService, messaging, properties, fixedClock);
            GameService gameService = new GameService(repository, scoringService, leaderboardService, timerService, sessionService, messaging, properties, fixedClock);

            CreateGameResponse created = gameService.createGame(new CreateGameRequest(
                    "State Machine Quiz",
                    List.of(
                            new QuestionInput("Q1", List.of("A", "B", "C", "D"), 1, 10),
                            new QuestionInput("Q2", List.of("A", "B", "C", "D"), 3, 10)
                    )
            ));

            // Cannot call next before starting
            assertThrows(IllegalGameStateException.class,
                    () -> gameService.nextQuestion(created.gameId(), created.hostSecret()));

            // Start -> QUESTION_OPEN (Q1)
            var s1 = gameService.startGame(created.gameId(), created.hostSecret());
            assertEquals(GameState.QUESTION_OPEN, s1.state());

            // Verify QuestionBroadcastEvent never carries correctIndex
            boolean sawQuestionEvent = payloads.stream().anyMatch(QuestionBroadcastEvent.class::isInstance);
            assertEquals(true, sawQuestionEvent);
            assertFalse(QuestionBroadcastEvent.class.getRecordComponents().length > 0
                    && List.of(QuestionBroadcastEvent.class.getRecordComponents()).stream()
                    .anyMatch(c -> c.getName().equals("correctIndex")));

            // Cannot start twice or call next while QUESTION_OPEN
            assertThrows(IllegalGameStateException.class,
                    () -> gameService.startGame(created.gameId(), created.hostSecret()));
            assertThrows(IllegalGameStateException.class,
                    () -> gameService.nextQuestion(created.gameId(), created.hostSecret()));

            // Close Q1 -> next opens Q2 -> close Q2 -> next finishes game
            gameService.closeQuestionIfOpen(created.gameId(), 0);
            var s2 = gameService.nextQuestion(created.gameId(), created.hostSecret());
            assertEquals(GameState.QUESTION_OPEN, s2.state());
            assertEquals(1, s2.currentQuestionIndex());

            gameService.closeQuestionIfOpen(created.gameId(), 1);
            var finished = gameService.nextQuestion(created.gameId(), created.hostSecret());
            assertEquals(GameState.FINISHED, finished.state());

            // Cannot join, end, or advance after FINISHED
            assertThrows(IllegalGameStateException.class,
                    () -> sessionService.joinGame(new JoinGameRequest(created.joinCode(), "latecomer")));
            assertThrows(IllegalGameStateException.class,
                    () -> gameService.endGame(created.gameId(), created.hostSecret()));
            assertThrows(IllegalGameStateException.class,
                    () -> gameService.nextQuestion(created.gameId(), created.hostSecret()));
        } finally {
            scheduler.shutdownNow();
        }
    }
}

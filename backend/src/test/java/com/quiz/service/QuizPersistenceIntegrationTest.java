package com.quiz.service;

import com.quiz.dto.AnswerSubmissionRequest;
import com.quiz.dto.CreateGameRequest;
import com.quiz.dto.JoinGameRequest;
import com.quiz.dto.QuestionInput;
import com.quiz.model.GameState;
import com.quiz.persistence.repo.AnswerEntityRepository;
import com.quiz.persistence.repo.GameEntityRepository;
import com.quiz.persistence.repo.PlayerEntityRepository;
import com.quiz.persistence.repo.QuestionEntityRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class QuizPersistenceIntegrationTest {

    @Autowired private GameService gameService;
    @Autowired private PlayerSessionService sessionService;
    @Autowired private QuizPersistencePort persistencePort;
    @Autowired private GameEntityRepository gameEntityRepository;
    @Autowired private QuestionEntityRepository questionEntityRepository;
    @Autowired private PlayerEntityRepository playerEntityRepository;
    @Autowired private AnswerEntityRepository answerEntityRepository;

    @Test
    void persistsDurableGamePlayersAnswersAndHistoryAsynchronously() throws Exception {
        var created = gameService.createGame(new CreateGameRequest(
                "Persisted Quiz",
                List.of(new QuestionInput("2+2?", List.of("3", "4", "5", "6"), 1, 10))
        ));
        var p1 = sessionService.joinGame(new JoinGameRequest(created.joinCode(), "DbAlice"));
        var q1 = gameService.startGame(created.gameId(), created.hostSecret());
        gameService.submitAnswer(
                new AnswerSubmissionRequest(created.gameId(), q1.currentQuestion().questionId(), p1.playerId(), p1.reconnectToken(), 1),
                p1.playerId()
        );
        gameService.closeQuestionIfOpen(created.gameId(), 0);
        gameService.nextQuestion(created.gameId(), created.hostSecret());

        // Wait briefly for the single background quiz-db-writer thread to flush
        long deadline = System.currentTimeMillis() + 5_000L;
        while (System.currentTimeMillis() < deadline) {
            var gOpt = gameEntityRepository.findById(created.gameId());
            if (gOpt.isPresent() && gOpt.get().getState() == GameState.FINISHED) {
                break;
            }
            Thread.sleep(50);
        }

        var savedGame = gameEntityRepository.findById(created.gameId()).orElseThrow();
        assertEquals(GameState.FINISHED, savedGame.getState());
        assertEquals(1, questionEntityRepository.findByGameIdOrderByQuestionIndexAsc(created.gameId()).size());
        var savedPlayers = playerEntityRepository.findByGameIdOrderByScoreDescJoinedAtMsAsc(created.gameId());
        assertEquals(1, savedPlayers.size());
        assertTrue(savedPlayers.get(0).getScore() >= 500);
        assertEquals(1, savedPlayers.get(0).getFinalRank());
        assertFalse(answerEntityRepository.findAll().isEmpty());

        var history = sessionService.getRecentGames();
        assertTrue(history.stream().anyMatch(h -> h.gameId().equals(created.gameId()) && h.state() == GameState.FINISHED));

        var fallbackSnapshot = persistencePort.findFinishedSnapshot(created.gameId(), p1.playerId(), 10, System.currentTimeMillis());
        assertTrue(fallbackSnapshot.isPresent());
        assertEquals(1, fallbackSnapshot.get().myRank());
    }
}

package com.quiz.controller;

import com.quiz.dto.CreateGameRequest;
import com.quiz.dto.CreateGameResponse;
import com.quiz.dto.GameHistoryItemDto;
import com.quiz.dto.GameStateSnapshot;
import com.quiz.service.GameService;
import com.quiz.service.PlayerSessionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/games")
public class HostController {

    private final GameService gameService;
    private final PlayerSessionService sessionService;

    public HostController(GameService gameService, PlayerSessionService sessionService) {
        this.gameService = gameService;
        this.sessionService = sessionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateGameResponse createGame(@Valid @RequestBody CreateGameRequest request) {
        return gameService.createGame(request);
    }

    @PostMapping("/{id}/start")
    public GameStateSnapshot startGame(
            @PathVariable("id") String gameId,
            @RequestHeader(value = "X-Host-Secret", required = false) String hostSecret
    ) {
        return gameService.startGame(gameId, hostSecret);
    }

    @PostMapping("/{id}/close")
    public GameStateSnapshot closeQuestionNow(
            @PathVariable("id") String gameId,
            @RequestHeader(value = "X-Host-Secret", required = false) String hostSecret
    ) {
        return gameService.closeQuestionNow(gameId, hostSecret);
    }

    @PostMapping("/{id}/next")
    public GameStateSnapshot nextQuestion(
            @PathVariable("id") String gameId,
            @RequestHeader(value = "X-Host-Secret", required = false) String hostSecret
    ) {
        return gameService.nextQuestion(gameId, hostSecret);
    }

    @PostMapping("/{id}/end")
    public GameStateSnapshot endGame(
            @PathVariable("id") String gameId,
            @RequestHeader(value = "X-Host-Secret", required = false) String hostSecret
    ) {
        return gameService.endGame(gameId, hostSecret);
    }

    @GetMapping("/{id}/state")
    public GameStateSnapshot getGameState(
            @PathVariable("id") String gameId,
            @RequestParam(value = "playerId", required = false) String playerId
    ) {
        return sessionService.getGameState(gameId, playerId);
    }

    @GetMapping("/history")
    public List<GameHistoryItemDto> getGameHistory() {
        return sessionService.getRecentGames();
    }
}

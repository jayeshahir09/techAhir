package com.quiz.controller;

import com.quiz.dto.GameStateSnapshot;
import com.quiz.dto.JoinGameRequest;
import com.quiz.dto.JoinGameResponse;
import com.quiz.dto.ReconnectRequest;
import com.quiz.service.PlayerSessionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/games")
public class PlayerController {

    private final PlayerSessionService sessionService;

    public PlayerController(PlayerSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping("/join")
    public JoinGameResponse joinGame(@Valid @RequestBody JoinGameRequest request) {
        return sessionService.joinGame(request);
    }

    @PostMapping("/reconnect")
    public GameStateSnapshot reconnect(@Valid @RequestBody ReconnectRequest request) {
        return sessionService.reconnect(request);
    }
}

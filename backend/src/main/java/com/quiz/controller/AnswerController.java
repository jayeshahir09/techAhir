package com.quiz.controller;

import com.quiz.dto.AnswerSubmissionRequest;
import com.quiz.dto.PersonalQueueEvent;
import com.quiz.model.AnswerStatus;
import com.quiz.service.GameService;
import jakarta.validation.Valid;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.Clock;

@Controller
public class AnswerController {

    private final GameService gameService;
    private final SimpMessagingTemplate messagingTemplate;
    private final Clock clock;

    public AnswerController(GameService gameService, SimpMessagingTemplate messagingTemplate, Clock clock) {
        this.gameService = gameService;
        this.messagingTemplate = messagingTemplate;
        this.clock = clock;
    }

    @MessageMapping("/answer")
    public void submitAnswer(@Valid @Payload AnswerSubmissionRequest request, Principal principal) {
        String authenticatedPlayerId = (principal != null && !principal.getName().startsWith("anon_"))
                ? principal.getName()
                : null;
        gameService.submitAnswer(request, authenticatedPlayerId);
    }

    @MessageExceptionHandler
    public void handleMessageException(Exception ex, Principal principal) {
        if (principal == null || principal.getName().startsWith("anon_")) {
            return;
        }
        PersonalQueueEvent errorAck = PersonalQueueEvent.ack(
                null,
                null,
                AnswerStatus.INVALID,
                ex.getMessage() != null ? ex.getMessage() : "Invalid answer payload",
                null,
                0,
                0,
                clock.millis()
        );
        messagingTemplate.convertAndSendToUser(principal.getName(), "/queue/me", errorAck);
    }
}

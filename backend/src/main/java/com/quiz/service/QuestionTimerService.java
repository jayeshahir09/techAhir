package com.quiz.service;

import com.quiz.model.Game;
import org.springframework.stereotype.Service;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Service
public class QuestionTimerService {

    private final ScheduledExecutorService scheduler;

    public QuestionTimerService(ScheduledExecutorService scheduler) {
        this.scheduler = scheduler;
    }

    public void scheduleQuestionClose(Game game, long delayMs, Runnable onClose) {
        cancelPendingClose(game);
        long safeDelay = Math.max(0L, delayMs);
        ScheduledFuture<?> future = scheduler.schedule(onClose, safeDelay, TimeUnit.MILLISECONDS);
        game.setPendingCloseFuture(future);
    }

    public void cancelPendingClose(Game game) {
        ScheduledFuture<?> existing = game.getPendingCloseFuture();
        if (existing != null && !existing.isDone()) {
            existing.cancel(false);
        }
        game.setPendingCloseFuture(null);
    }
}

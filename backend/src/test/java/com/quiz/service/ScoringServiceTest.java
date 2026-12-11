package com.quiz.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoringServiceTest {

    private final ScoringService scoringService = new ScoringService();

    @Test
    void wrongAnswerAlwaysScoresZero() {
        assertEquals(0, scoringService.calculatePoints(false, 10_000L, 20_000L, 10_000L));
        assertEquals(0, scoringService.calculatePoints(false, 10_000L, 20_000L, 20_000L));
    }

    @Test
    void instantAnswerScoresMaximum1000() {
        long start = 1_000_000L;
        long duration = 10_000L;
        long deadline = start + duration;

        assertEquals(1000, scoringService.calculatePoints(true, duration, deadline, start));
    }

    @Test
    void halfTimeAnswerScores750() {
        long start = 1_000_000L;
        long duration = 10_000L;
        long deadline = start + duration;

        assertEquals(750, scoringService.calculatePoints(true, duration, deadline, start + 5_000L));
    }

    @Test
    void lastMillisecondScores500() {
        long start = 1_000_000L;
        long duration = 10_000L;
        long deadline = start + duration;

        assertEquals(500, scoringService.calculatePoints(true, duration, deadline, deadline - 1L));
    }

    @Test
    void exactDeadlineAndGraceWindowScoreBase500() {
        long start = 1_000_000L;
        long duration = 10_000L;
        long deadline = start + duration;

        assertEquals(500, scoringService.calculatePoints(true, duration, deadline, deadline));
        assertEquals(500, scoringService.calculatePoints(true, duration, deadline, deadline + 250L));
    }
}

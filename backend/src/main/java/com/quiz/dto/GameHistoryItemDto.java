package com.quiz.dto;

import com.quiz.model.GameState;

import java.util.List;

public record GameHistoryItemDto(
        String gameId,
        String joinCode,
        String title,
        GameState state,
        int totalQuestions,
        long createdAtMs,
        Long finishedAtMs,
        List<LeaderboardEntryDto> topLeaderboard
) {
}

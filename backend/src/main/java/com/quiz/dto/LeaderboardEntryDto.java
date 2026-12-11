package com.quiz.dto;

public record LeaderboardEntryDto(
        int rank,
        String playerId,
        String nickname,
        int score
) {
}

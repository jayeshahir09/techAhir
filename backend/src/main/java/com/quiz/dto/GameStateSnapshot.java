package com.quiz.dto;

import com.quiz.model.GameState;

import java.util.List;

public record GameStateSnapshot(
        String gameId,
        String joinCode,
        String title,
        GameState state,
        int totalQuestions,
        int currentQuestionIndex,
        int playerCount,
        int answeredCount,
        QuestionPublicView currentQuestion,
        Integer correctIndex,
        List<Integer> optionCounts,
        List<LeaderboardEntryDto> topLeaderboard,
        List<String> recentPlayers,
        String playerId,
        String nickname,
        Integer myScore,
        Integer myRank,
        Integer myStreak,
        Integer myBestStreak,
        boolean alreadyAnswered,
        PlayerAnswerSummaryDto myAnswer,
        long serverNow
) {
}

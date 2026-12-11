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
        List<LeaderboardEntryDto> topLeaderboard,
        String playerId,
        String nickname,
        Integer myScore,
        Integer myRank,
        boolean alreadyAnswered,
        PlayerAnswerSummaryDto myAnswer,
        long serverNow
) {
}

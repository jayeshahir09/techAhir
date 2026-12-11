package com.quiz.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(
        name = "quiz_answers",
        indexes = @Index(name = "idx_quiz_answers_game_q", columnList = "game_id,question_id")
)
public class AnswerEntity {

    @Id
    @Column(length = 128)
    private String id;

    @Column(name = "game_id", nullable = false, length = 40)
    private String gameId;

    @Column(name = "question_id", nullable = false, length = 64)
    private String questionId;

    @Column(name = "player_id", nullable = false, length = 48)
    private String playerId;

    @Column(name = "selected_option", nullable = false)
    private int selectedOption;

    @Column(nullable = false)
    private boolean correct;

    @Column(name = "points_awarded", nullable = false)
    private int pointsAwarded;

    @Column(name = "received_at_ms", nullable = false)
    private long receivedAtMs;

    @Column(name = "response_time_ms", nullable = false)
    private long responseTimeMs;

    protected AnswerEntity() {
    }

    public AnswerEntity(
            String id,
            String gameId,
            String questionId,
            String playerId,
            int selectedOption,
            boolean correct,
            int pointsAwarded,
            long receivedAtMs,
            long responseTimeMs
    ) {
        this.id = id;
        this.gameId = gameId;
        this.questionId = questionId;
        this.playerId = playerId;
        this.selectedOption = selectedOption;
        this.correct = correct;
        this.pointsAwarded = pointsAwarded;
        this.receivedAtMs = receivedAtMs;
        this.responseTimeMs = responseTimeMs;
    }

    public String getId() { return id; }
    public String getGameId() { return gameId; }
    public String getQuestionId() { return questionId; }
    public String getPlayerId() { return playerId; }
    public int getSelectedOption() { return selectedOption; }
    public boolean isCorrect() { return correct; }
    public int getPointsAwarded() { return pointsAwarded; }
    public long getReceivedAtMs() { return receivedAtMs; }
    public long getResponseTimeMs() { return responseTimeMs; }
}

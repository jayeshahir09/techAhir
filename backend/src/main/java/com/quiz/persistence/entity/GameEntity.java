package com.quiz.persistence.entity;

import com.quiz.model.GameState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(
        name = "quiz_games",
        indexes = {
                @Index(name = "idx_quiz_games_created", columnList = "created_at_ms"),
                @Index(name = "idx_quiz_games_join_code", columnList = "join_code")
        }
)
public class GameEntity {

    @Id
    @Column(length = 40)
    private String id;

    @Column(name = "join_code", nullable = false, length = 12)
    private String joinCode;

    @Column(nullable = false, length = 120)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private GameState state;

    @Column(name = "total_questions", nullable = false)
    private int totalQuestions;

    @Column(name = "created_at_ms", nullable = false)
    private long createdAtMs;

    @Column(name = "finished_at_ms")
    private Long finishedAtMs;

    protected GameEntity() {
    }

    public GameEntity(String id, String joinCode, String title, GameState state, int totalQuestions, long createdAtMs) {
        this.id = id;
        this.joinCode = joinCode;
        this.title = title;
        this.state = state;
        this.totalQuestions = totalQuestions;
        this.createdAtMs = createdAtMs;
    }

    public String getId() { return id; }
    public String getJoinCode() { return joinCode; }
    public String getTitle() { return title; }
    public GameState getState() { return state; }
    public void setState(GameState state) { this.state = state; }
    public int getTotalQuestions() { return totalQuestions; }
    public long getCreatedAtMs() { return createdAtMs; }
    public Long getFinishedAtMs() { return finishedAtMs; }
    public void setFinishedAtMs(Long finishedAtMs) { this.finishedAtMs = finishedAtMs; }
}

package com.quiz.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(
        name = "quiz_players",
        indexes = @Index(name = "idx_quiz_players_game_score", columnList = "game_id,score")
)
public class PlayerEntity {

    @Id
    @Column(length = 48)
    private String id;

    @Column(name = "game_id", nullable = false, length = 40)
    private String gameId;

    @Column(nullable = false, length = 32)
    private String nickname;

    @Column(nullable = false)
    private int score;

    @Column(name = "final_rank")
    private Integer finalRank;

    @Column(name = "joined_at_ms", nullable = false)
    private long joinedAtMs;

    protected PlayerEntity() {
    }

    public PlayerEntity(String id, String gameId, String nickname, int score, Integer finalRank, long joinedAtMs) {
        this.id = id;
        this.gameId = gameId;
        this.nickname = nickname;
        this.score = score;
        this.finalRank = finalRank;
        this.joinedAtMs = joinedAtMs;
    }

    public String getId() { return id; }
    public String getGameId() { return gameId; }
    public String getNickname() { return nickname; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public Integer getFinalRank() { return finalRank; }
    public void setFinalRank(Integer finalRank) { this.finalRank = finalRank; }
    public long getJoinedAtMs() { return joinedAtMs; }
}

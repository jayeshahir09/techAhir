package com.quiz.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(
        name = "quiz_questions",
        indexes = @Index(name = "idx_quiz_questions_game", columnList = "game_id,question_index")
)
public class QuestionEntity {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "game_id", nullable = false, length = 40)
    private String gameId;

    @Column(name = "question_index", nullable = false)
    private int questionIndex;

    @Column(nullable = false, length = 400)
    private String text;

    @Column(name = "option_a", nullable = false, length = 150)
    private String optionA;

    @Column(name = "option_b", nullable = false, length = 150)
    private String optionB;

    @Column(name = "option_c", nullable = false, length = 150)
    private String optionC;

    @Column(name = "option_d", nullable = false, length = 150)
    private String optionD;

    @Column(name = "correct_index", nullable = false)
    private int correctIndex;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    protected QuestionEntity() {
    }

    public QuestionEntity(
            String id,
            String gameId,
            int questionIndex,
            String text,
            String optionA,
            String optionB,
            String optionC,
            String optionD,
            int correctIndex,
            long durationMs
    ) {
        this.id = id;
        this.gameId = gameId;
        this.questionIndex = questionIndex;
        this.text = text;
        this.optionA = optionA;
        this.optionB = optionB;
        this.optionC = optionC;
        this.optionD = optionD;
        this.correctIndex = correctIndex;
        this.durationMs = durationMs;
    }

    public String getId() { return id; }
    public String getGameId() { return gameId; }
    public int getQuestionIndex() { return questionIndex; }
    public String getText() { return text; }
    public String getOptionA() { return optionA; }
    public String getOptionB() { return optionB; }
    public String getOptionC() { return optionC; }
    public String getOptionD() { return optionD; }
    public int getCorrectIndex() { return correctIndex; }
    public long getDurationMs() { return durationMs; }
}

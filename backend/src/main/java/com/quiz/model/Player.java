package com.quiz.model;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class Player {

    private final String id;
    private final String gameId;
    private final String nickname;
    private final String reconnectToken;
    private final long joinedAtMs;
    private final AtomicInteger score = new AtomicInteger(0);
    private final AtomicLong totalResponseMs = new AtomicLong(0);
    private final AtomicInteger currentStreak = new AtomicInteger(0);
    private final AtomicInteger bestStreak = new AtomicInteger(0);
    private final ConcurrentHashMap<String, AnswerRecord> answersByQuestion = new ConcurrentHashMap<>();

    public Player(String id, String gameId, String nickname, String reconnectToken, long joinedAtMs) {
        this.id = id;
        this.gameId = gameId;
        this.nickname = nickname;
        this.reconnectToken = reconnectToken;
        this.joinedAtMs = joinedAtMs;
    }

    public String getId() {
        return id;
    }

    public String getGameId() {
        return gameId;
    }

    public String getNickname() {
        return nickname;
    }

    public String getReconnectToken() {
        return reconnectToken;
    }

    public long getJoinedAtMs() {
        return joinedAtMs;
    }

    public int getScore() {
        return score.get();
    }

    public long getTotalResponseMs() {
        return totalResponseMs.get();
    }

    public int getCurrentStreak() {
        return currentStreak.get();
    }

    public int getBestStreak() {
        return bestStreak.get();
    }

    public int addAnswerOutcome(String questionId, AnswerRecord record) {
        answersByQuestion.put(questionId, record);
        totalResponseMs.addAndGet(record.responseTimeMs());
        if (record.correct()) {
            int updated = currentStreak.incrementAndGet();
            bestStreak.accumulateAndGet(updated, Math::max);
        } else {
            currentStreak.set(0);
        }
        return score.addAndGet(record.pointsAwarded());
    }

    public void resetStreak() {
        currentStreak.set(0);
    }

    public AnswerRecord getAnswerForQuestion(String questionId) {
        return answersByQuestion.get(questionId);
    }

    public boolean hasAnswered(String questionId) {
        return answersByQuestion.containsKey(questionId);
    }
}

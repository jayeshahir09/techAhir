package com.quiz.model;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class Game {

    public record ActiveQuestionWindow(
            Question question,
            int questionIndex,
            long startedAtMs,
            long deadlineAtMs,
            long effectiveDeadlineAtMs
    ) {
    }

    private final String id;
    private final String joinCode;
    private final String title;
    private final String hostSecret;
    private final List<Question> questions;
    private final long createdAtMs;

    private final Object stateLock = new Object();
    private final ReentrantReadWriteLock answerStateLock = new ReentrantReadWriteLock();
    private volatile GameState state = GameState.WAITING;
    private volatile int currentQuestionIndex = -1;
    private volatile ActiveQuestionWindow activeWindow;
    private volatile ScheduledFuture<?> pendingCloseFuture;
    private volatile List<Integer> lastRoundOptionCounts;

    private final ConcurrentHashMap<String, Player> playersById = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> playerIdByNicknameLower = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> playerIdByReconnectToken = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AnswerRecord> answersByCompositeKey = new ConcurrentHashMap<>();
    private final AtomicInteger currentQuestionAnsweredCount = new AtomicInteger(0);
    private final java.util.concurrent.atomic.AtomicLong lastLobbyBroadcastMs = new java.util.concurrent.atomic.AtomicLong(0);

    public Game(String id, String joinCode, String title, String hostSecret, List<Question> questions, long createdAtMs) {
        this.id = id;
        this.joinCode = joinCode;
        this.title = title;
        this.hostSecret = hostSecret;
        this.questions = List.copyOf(questions);
        this.createdAtMs = createdAtMs;
    }

    public String getId() {
        return id;
    }

    public String getJoinCode() {
        return joinCode;
    }

    public String getTitle() {
        return title;
    }

    public String getHostSecret() {
        return hostSecret;
    }

    public List<Question> getQuestions() {
        return questions;
    }

    public long getCreatedAtMs() {
        return createdAtMs;
    }

    public Object getStateLock() {
        return stateLock;
    }

    public ReentrantReadWriteLock getAnswerStateLock() {
        return answerStateLock;
    }

    public GameState getState() {
        return state;
    }

    public void setState(GameState state) {
        this.state = state;
    }

    public int getCurrentQuestionIndex() {
        return currentQuestionIndex;
    }

    public void setCurrentQuestionIndex(int currentQuestionIndex) {
        this.currentQuestionIndex = currentQuestionIndex;
    }

    public ActiveQuestionWindow getActiveWindow() {
        return activeWindow;
    }

    public void setActiveWindow(ActiveQuestionWindow activeWindow) {
        this.activeWindow = activeWindow;
    }

    public ScheduledFuture<?> getPendingCloseFuture() {
        return pendingCloseFuture;
    }

    public void setPendingCloseFuture(ScheduledFuture<?> pendingCloseFuture) {
        this.pendingCloseFuture = pendingCloseFuture;
    }

    public List<Integer> getLastRoundOptionCounts() {
        return lastRoundOptionCounts;
    }

    public void setLastRoundOptionCounts(List<Integer> lastRoundOptionCounts) {
        this.lastRoundOptionCounts = lastRoundOptionCounts;
    }

    public ConcurrentHashMap<String, Player> getPlayersById() {
        return playersById;
    }

    public ConcurrentHashMap<String, String> getPlayerIdByNicknameLower() {
        return playerIdByNicknameLower;
    }

    public ConcurrentHashMap<String, String> getPlayerIdByReconnectToken() {
        return playerIdByReconnectToken;
    }

    public ConcurrentHashMap<String, AnswerRecord> getAnswersByCompositeKey() {
        return answersByCompositeKey;
    }

    public AtomicInteger getCurrentQuestionAnsweredCount() {
        return currentQuestionAnsweredCount;
    }

    public java.util.concurrent.atomic.AtomicLong getLastLobbyBroadcastMs() {
        return lastLobbyBroadcastMs;
    }

    public static String answerKey(String gameId, String questionId, String playerId) {
        return gameId + ":" + questionId + ":" + playerId;
    }
}

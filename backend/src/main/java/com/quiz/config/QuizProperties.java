package com.quiz.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "quiz")
public class QuizProperties {

    private long questionDurationMs = 10_000L;
    private long answerGraceMs = 300L;
    private int rateLimitPerSecond = 5;
    private int leaderboardTopN = 10;
    private int schedulerPoolSize = 4;
    private List<String> corsAllowedOrigins = List.of("http://localhost:5173", "http://127.0.0.1:5173");
    private WebSocketLimits websocket = new WebSocketLimits();

    public long getQuestionDurationMs() {
        return questionDurationMs;
    }

    public void setQuestionDurationMs(long questionDurationMs) {
        this.questionDurationMs = questionDurationMs;
    }

    public long getAnswerGraceMs() {
        return answerGraceMs;
    }

    public void setAnswerGraceMs(long answerGraceMs) {
        // Cap grace window at 300 ms per core design rules
        this.answerGraceMs = Math.min(300L, Math.max(0L, answerGraceMs));
    }

    public int getRateLimitPerSecond() {
        return rateLimitPerSecond;
    }

    public void setRateLimitPerSecond(int rateLimitPerSecond) {
        this.rateLimitPerSecond = rateLimitPerSecond;
    }

    public int getLeaderboardTopN() {
        return leaderboardTopN;
    }

    public void setLeaderboardTopN(int leaderboardTopN) {
        this.leaderboardTopN = leaderboardTopN;
    }

    public int getSchedulerPoolSize() {
        return schedulerPoolSize;
    }

    public void setSchedulerPoolSize(int schedulerPoolSize) {
        this.schedulerPoolSize = schedulerPoolSize;
    }

    public List<String> getCorsAllowedOrigins() {
        return corsAllowedOrigins;
    }

    public void setCorsAllowedOrigins(List<String> corsAllowedOrigins) {
        if (corsAllowedOrigins == null) {
            this.corsAllowedOrigins = List.of();
            return;
        }
        this.corsAllowedOrigins = corsAllowedOrigins.stream()
                .flatMap(item -> java.util.Arrays.stream(item.split(",")))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public WebSocketLimits getWebsocket() {
        return websocket;
    }

    public void setWebsocket(WebSocketLimits websocket) {
        this.websocket = websocket;
    }

    public static class WebSocketLimits {
        private int messageSizeLimitBytes = 16 * 1024;
        private int sendBufferSizeLimitBytes = 1024 * 1024;
        private int sendTimeLimitMs = 15_000;

        public int getMessageSizeLimitBytes() {
            return messageSizeLimitBytes;
        }

        public void setMessageSizeLimitBytes(int messageSizeLimitBytes) {
            this.messageSizeLimitBytes = messageSizeLimitBytes;
        }

        public int getSendBufferSizeLimitBytes() {
            return sendBufferSizeLimitBytes;
        }

        public void setSendBufferSizeLimitBytes(int sendBufferSizeLimitBytes) {
            this.sendBufferSizeLimitBytes = sendBufferSizeLimitBytes;
        }

        public int getSendTimeLimitMs() {
            return sendTimeLimitMs;
        }

        public void setSendTimeLimitMs(int sendTimeLimitMs) {
            this.sendTimeLimitMs = sendTimeLimitMs;
        }
    }
}

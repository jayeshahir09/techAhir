package com.quiz.dto;

public record ApiErrorResponse(
        long timestamp,
        int status,
        String error,
        String code,
        String message,
        String path
) {
}

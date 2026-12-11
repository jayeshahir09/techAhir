package com.quiz.model;

import java.util.List;

public record Question(
        String id,
        int index,
        String text,
        List<String> options,
        int correctIndex,
        long durationMs
) {
    public Question {
        options = List.copyOf(options);
    }
}

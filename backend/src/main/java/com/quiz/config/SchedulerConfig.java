package com.quiz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

@Configuration
public class SchedulerConfig {

    @Bean(destroyMethod = "shutdown")
    public ScheduledExecutorService quizScheduler(QuizProperties properties) {
        int poolSize = Math.max(2, properties.getSchedulerPoolSize());
        return Executors.newScheduledThreadPool(poolSize, runnable -> {
            Thread thread = new Thread(runnable, "quiz-timer");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}

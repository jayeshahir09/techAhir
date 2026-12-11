package com.quiz.exception;

import org.springframework.http.HttpStatus;

public class QuizExceptions {

    public static class GameNotFoundException extends QuizException {
        public GameNotFoundException(String message) {
            super(HttpStatus.NOT_FOUND, "GAME_NOT_FOUND", message);
        }
    }

    public static class InvalidJoinCodeException extends QuizException {
        public InvalidJoinCodeException(String message) {
            super(HttpStatus.NOT_FOUND, "INVALID_JOIN_CODE", message);
        }
    }

    public static class DuplicateNicknameException extends QuizException {
        public DuplicateNicknameException(String message) {
            super(HttpStatus.CONFLICT, "DUPLICATE_NICKNAME", message);
        }
    }

    public static class IllegalGameStateException extends QuizException {
        public IllegalGameStateException(String message) {
            super(HttpStatus.CONFLICT, "ILLEGAL_GAME_STATE", message);
        }
    }

    public static class InvalidReconnectTokenException extends QuizException {
        public InvalidReconnectTokenException(String message) {
            super(HttpStatus.UNAUTHORIZED, "INVALID_RECONNECT_TOKEN", message);
        }
    }

    public static class ForbiddenHostActionException extends QuizException {
        public ForbiddenHostActionException(String message) {
            super(HttpStatus.FORBIDDEN, "FORBIDDEN_HOST_ACTION", message);
        }
    }
}

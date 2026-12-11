package com.quiz.persistence.repo;

import com.quiz.persistence.entity.QuestionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuestionEntityRepository extends JpaRepository<QuestionEntity, String> {
    List<QuestionEntity> findByGameIdOrderByQuestionIndexAsc(String gameId);
}

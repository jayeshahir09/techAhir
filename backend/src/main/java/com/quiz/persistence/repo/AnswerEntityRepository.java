package com.quiz.persistence.repo;

import com.quiz.persistence.entity.AnswerEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnswerEntityRepository extends JpaRepository<AnswerEntity, String> {
}

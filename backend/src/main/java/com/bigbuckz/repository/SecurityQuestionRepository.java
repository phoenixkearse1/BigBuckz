package com.bigbuckz.repository;

import com.bigbuckz.model.SecurityQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SecurityQuestionRepository extends JpaRepository<SecurityQuestion, Short> {
}

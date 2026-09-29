package com.bigbuckz.repository;

import com.bigbuckz.model.LoginAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, Long> {

    List<LoginAttempt> findByUserIdOrderByAttemptedAtDesc(Long userId);
}

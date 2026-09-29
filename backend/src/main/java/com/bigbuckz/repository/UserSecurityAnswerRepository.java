package com.bigbuckz.repository;

import com.bigbuckz.model.UserSecurityAnswer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserSecurityAnswerRepository extends JpaRepository<UserSecurityAnswer, Long> {

    List<UserSecurityAnswer> findByUserId(Long userId);
}

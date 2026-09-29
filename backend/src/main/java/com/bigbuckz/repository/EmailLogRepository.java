package com.bigbuckz.repository;

import com.bigbuckz.model.EmailLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmailLogRepository extends JpaRepository<EmailLog, Long> {

    List<EmailLog> findByUserIdOrderBySentAtDesc(Long userId);
}

package com.bigbuckz.repository;

import com.bigbuckz.model.EmailLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;

public interface EmailLogRepository extends JpaRepository<EmailLog, Long> {

    List<EmailLog> findByUserIdOrderBySentAtDesc(Long userId);

    boolean existsByUserIdAndEmailTypeAndDeliveryStatus(Long userId, String emailType, String deliveryStatus);

    boolean existsByUserIdAndEmailTypeAndDeliveryStatusAndSentAtBetween(
        Long userId,
        String emailType,
        String deliveryStatus,
        OffsetDateTime start,
        OffsetDateTime end
    );
}

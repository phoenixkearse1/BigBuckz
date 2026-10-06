package com.bigbuckz.repository;

import com.bigbuckz.model.UserRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserRequestRepository extends JpaRepository<UserRequest, Long> {

    List<UserRequest> findByRequestStatus(String requestStatus);
    List<UserRequest> findTop10ByOrderByCreatedAtDesc();
}

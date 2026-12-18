package com.fms.hr_crm.auth.repository;

import com.fms.hr_crm.auth.entity.LoginEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LoginEventRepository extends JpaRepository<LoginEvent, UUID> {

    List<LoginEvent> findTop20ByUserIdOrderByCreatedAtDesc(UUID userId);
}

package com.fms.hr_crm.platform.plan;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlanRepository extends JpaRepository<Plan, UUID> {

    Optional<Plan> findByCode(String code);

    boolean existsByCode(String code);

    List<Plan> findAllByOrderBySortOrderAscNameAsc();

    List<Plan> findAllByActiveTrueOrderBySortOrderAscNameAsc();
}

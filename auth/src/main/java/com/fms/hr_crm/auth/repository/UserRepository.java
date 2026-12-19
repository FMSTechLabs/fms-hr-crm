package com.fms.hr_crm.auth.repository;

import com.fms.hr_crm.auth.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByUserType(com.fms.hr_crm.auth.entity.UserType userType);

    Optional<User> findByNormalizedEmail(String normalizedEmail);

    boolean existsByNormalizedEmail(String normalizedEmail);

    java.util.List<User> findAllByNormalizedEmailIsNull();

    java.util.List<User> findAllByUserTypeAndTenantIdIsNotNull(com.fms.hr_crm.auth.entity.UserType userType);
}

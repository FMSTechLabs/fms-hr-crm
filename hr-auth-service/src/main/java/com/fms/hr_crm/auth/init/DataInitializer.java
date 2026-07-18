package com.fms.hr_crm.auth.init;

import com.fms.hr_crm.auth.entity.*;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.model.UserRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Seeds default users on first startup if the users table is empty.
 * Change all passwords immediately after first login in any environment.
 */
@Component
@Slf4j
public class DataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
        }

        // Platform users — tenantId is null
        createUser("owner@hrcrm.local",  "Owner123!",  "Platform", "Owner", UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null);
//        createUser("admin@hrcrm.local",  "Admin123!",  "Platform", "Admin", UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null, null);
//        createUser("support@hrcrm.local","Support123!","Support",  "Admin", UserRole.PLATFORM_ADMINN,  UserType.PLATFORM, null, null);

        // Demo tenant users (tenantId=1, tenant="Demo Corp")
        createUser("admin@demo.local",     "Admin123!", "Tenant", "Admin",   UserRole.TENANT_ADMIN, UserType.TENANT, UUID.randomUUID() );
        createUser("recruiter@demo.local", "Admin123!", "John",   "Doe",     UserRole.TENANT_AGENT,    UserType.TENANT, UUID.randomUUID() );

        log.warn("Seeded default users — change all passwords before going to production");
    }

    private void createUser(String email, String rawPassword,
                            String firstName, String lastName,
                            UserRole role, UserType userType,
                            UUID tenantId) {
        var user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setRole(role);
        user.setUserType(userType);
        user.setTenantId(tenantId);
        user.setMustChangePassword(true);
        userRepository.save(user);
        log.info("Seeded user {} ({}/{})", email, userType, role);
    }
}

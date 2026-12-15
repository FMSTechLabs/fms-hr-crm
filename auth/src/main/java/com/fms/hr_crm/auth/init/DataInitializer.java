package com.fms.hr_crm.auth.init;

import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.model.UserRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.UUID;

/**
 * Seeds users on first startup, only while the users table is empty.
 * <ul>
 *   <li>{@code app.seed.demo-users=true} (local, h2): the demo owner, tenant admin and agent.</li>
 *   <li>otherwise (preprod, prod): one platform admin from {@code BOOTSTRAP_ADMIN_EMAIL} /
 *       {@code BOOTSTRAP_ADMIN_PASSWORD}, who must change the password on first login.</li>
 * </ul>
 */
@Component
@org.springframework.core.annotation.Order(100)
@Slf4j
public class DataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean seedDemoUsers;
    private final String bootstrapAdminEmail;
    private final String bootstrapAdminPassword;

    public DataInitializer(UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.seed.demo-users:false}") boolean seedDemoUsers,
                           @Value("${app.bootstrap.admin-email:}") String bootstrapAdminEmail,
                           @Value("${app.bootstrap.admin-password:}") String bootstrapAdminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.seedDemoUsers = seedDemoUsers;
        this.bootstrapAdminEmail = bootstrapAdminEmail;
        this.bootstrapAdminPassword = bootstrapAdminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
        }
        if (seedDemoUsers) {
            seedDemoUsers();
        } else {
            seedBootstrapAdmin();
        }
    }

    private void seedDemoUsers() {
        createUser("owner@hrcrm.local", "Owner123!", "Platform", "Owner", UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null);
        createUser("admin@demo.local", "Admin123!", "Tenant", "Admin", UserRole.TENANT_ADMIN, UserType.TENANT, UUID.randomUUID());
        createUser("recruiter@demo.local", "Admin123!", "John", "Doe", UserRole.TENANT_AGENT, UserType.TENANT, UUID.randomUUID());
        log.warn("Seeded demo users — for local development only");
    }

    private void seedBootstrapAdmin() {
        if (!StringUtils.hasText(bootstrapAdminEmail) || !StringUtils.hasText(bootstrapAdminPassword)) {
            log.warn("Users table is empty and BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD are not set: "
                    + "no one can log in until they are");
            return;
        }
        createUser(bootstrapAdminEmail.trim(), bootstrapAdminPassword, "Platform", "Admin",
                UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null);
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

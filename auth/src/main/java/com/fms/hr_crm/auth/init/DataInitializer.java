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
 * Seeds users on startup.
 * <ul>
 *   <li>{@code app.seed.demo-users=true} (local, h2): the demo platform owner, only while the users table is empty
 *       (the platform module adds the demo tenant).</li>
 *   <li>otherwise (preprod, prod): one platform admin from {@code app.bootstrap.admin-email} /
 *       {@code BOOTSTRAP_ADMIN_PASSWORD} while no platform user exists yet, even if agencies already signed up;
 *       they must change the password on first login. Never touches an existing account.</li>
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
        if (seedDemoUsers) {
            if (userRepository.count() == 0) {
                seedDemoUsers();
            }
            return;
        }
        if (!userRepository.existsByUserType(UserType.PLATFORM)) {
            seedBootstrapAdmin();
        }
    }

    private void seedDemoUsers() {
        createUser("owner@hrcrm.local", "Owner123!", "Platform", "Owner", UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null);
        // The demo tenant and its users are created by the platform module (DemoTenantSeeder), inside a real tenant
        log.warn("Seeded demo platform owner — for local development only");
    }

    private void seedBootstrapAdmin() {
        if (!StringUtils.hasText(bootstrapAdminEmail) || !StringUtils.hasText(bootstrapAdminPassword)) {
            log.warn("No platform admin exists and app.bootstrap.admin-email / BOOTSTRAP_ADMIN_PASSWORD are not set: "
                    + "no one can manage the platform until they are");
            return;
        }
        if (userRepository.existsByNormalizedEmail(User.normalizeEmail(bootstrapAdminEmail.trim()))) {
            log.warn("No platform admin exists, but the bootstrap admin email {} already belongs to another account "
                    + "(for example an agency user); set app.bootstrap.admin-email to a different address",
                    bootstrapAdminEmail.trim());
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

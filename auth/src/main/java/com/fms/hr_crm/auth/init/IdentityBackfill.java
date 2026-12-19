package com.fms.hr_crm.auth.init;

import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.MembershipService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fills the identity fields added in SaaS Phase 1.3 for users created before them: the normalized email and a
 * tenant membership for every tenant user. Runs on every start-up after the seed users exist; does nothing once
 * everything is filled in.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
@Slf4j
public class IdentityBackfill implements ApplicationRunner {

    private final UserRepository userRepository;
    private final MembershipService membershipService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var withoutNormalizedEmail = userRepository.findAllByNormalizedEmailIsNull();
        for (User user : withoutNormalizedEmail) {
            user.setEmail(user.getEmail());
            userRepository.save(user);
        }
        var tenantUsers = userRepository.findAllByUserTypeAndTenantIdIsNotNull(UserType.TENANT);
        tenantUsers.forEach(membershipService::ensureForUser);
        if (!withoutNormalizedEmail.isEmpty()) {
            log.info("Back-filled normalized email for {} user(s)", withoutNormalizedEmail.size());
        }
        log.debug("Checked memberships of {} tenant user(s)", tenantUsers.size());
    }
}

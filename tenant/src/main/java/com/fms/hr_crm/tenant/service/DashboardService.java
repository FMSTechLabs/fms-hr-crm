package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.model.dto.response.DashboardResponse;
import com.fms.hr_crm.tenant.model.enums.DealStatus;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardService {

    private final LeadRepository leadRepository;
    private final ClientRepository clientRepository;
    private final PropertyRepository propertyRepository;
    private final DealRepository dealRepository;
    private final TenantUserRepository userRepository;

    public DashboardResponse getDashboard(UUID tenantId) {
        log.info("Building dashboard for tenant {}", tenantId);
        return new DashboardResponse(
                leadRepository.countByTenantId(tenantId),
                clientRepository.countByTenantId(tenantId),
                propertyRepository.countByTenantId(tenantId),
                dealRepository.countByTenantIdAndStatus(tenantId, DealStatus.OPEN)
                        + dealRepository.countByTenantIdAndStatus(tenantId, DealStatus.UNDER_CONTRACT)
                        + dealRepository.countByTenantIdAndStatus(tenantId, DealStatus.CLOSED_WON)
                        + dealRepository.countByTenantIdAndStatus(tenantId, DealStatus.CLOSED_LOST),
                dealRepository.countByTenantIdAndStatus(tenantId, DealStatus.OPEN)
                        + dealRepository.countByTenantIdAndStatus(tenantId, DealStatus.UNDER_CONTRACT),
                dealRepository.countByTenantIdAndStatus(tenantId, DealStatus.CLOSED_WON),
                userRepository.findAllByTenantIdAndStatusNot(tenantId, UserStatus.DELETED).size()
        );
    }
}

package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateDealRequest;
import com.fms.hr_crm.tenant.model.dto.request.UpdateDealRequest;
import com.fms.hr_crm.tenant.model.dto.response.DealResponse;
import com.fms.hr_crm.tenant.model.entity.Deal;
import com.fms.hr_crm.tenant.model.enums.DealStatus;
import com.fms.hr_crm.tenant.repository.DealRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DealService {

    private final DealRepository dealRepository;

    public List<DealResponse> listDeals(UUID tenantId) {
        log.debug("Listing deals for tenant {}", tenantId);
        return dealRepository.findAllByTenantId(tenantId).stream()
                .map(DealResponse::from)
                .toList();
    }

    public List<DealResponse> listMyDeals(UUID tenantId, UUID agentId) {
        return dealRepository.findAllByTenantIdAndAgentId(tenantId, agentId).stream()
                .map(DealResponse::from)
                .toList();
    }

    public DealResponse getDeal(UUID tenantId, UUID dealId) {
        return DealResponse.from(findOrThrow(tenantId, dealId));
    }

    @Transactional
    public DealResponse createDeal(UUID tenantId, UUID agentId, CreateDealRequest request) {
        log.info("Creating deal for tenant {}, agent {}", tenantId, agentId);
        var deal = Deal.builder()
                .tenantId(tenantId)
                .propertyId(request.propertyId())
                .clientId(request.clientId())
                .agentId(agentId)
                .salePrice(request.salePrice())
                .commission(request.commission())
                .build();
        return DealResponse.from(dealRepository.save(deal));
    }

    @Transactional
    public DealResponse updateDeal(UUID tenantId, UUID dealId, UpdateDealRequest request) {
        log.info("Updating deal {} for tenant {}", dealId, tenantId);
        var deal = findOrThrow(tenantId, dealId);
        if (request.status() != null) {
            deal.setStatus(request.status());
            if (request.status() == DealStatus.CLOSED_WON || request.status() == DealStatus.CLOSED_LOST) {
                deal.setClosedAt(LocalDateTime.now());
            }
        }
        if (request.salePrice() != null) deal.setSalePrice(request.salePrice());
        if (request.commission() != null) deal.setCommission(request.commission());
        return DealResponse.from(dealRepository.save(deal));
    }

    @Transactional
    public void deleteDeal(UUID tenantId, UUID dealId) {
        log.info("Deleting deal {} for tenant {}", dealId, tenantId);
        dealRepository.delete(findOrThrow(tenantId, dealId));
    }

    private Deal findOrThrow(UUID tenantId, UUID dealId) {
        return dealRepository.findByIdAndTenantId(dealId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Deal", dealId));
    }
}

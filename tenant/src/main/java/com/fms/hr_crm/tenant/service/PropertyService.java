package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreatePropertyRequest;
import com.fms.hr_crm.tenant.model.dto.request.UpdatePropertyRequest;
import com.fms.hr_crm.tenant.model.dto.response.PropertyResponse;
import com.fms.hr_crm.tenant.model.entity.Property;
import com.fms.hr_crm.tenant.repository.PropertyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PropertyService {

    private final PropertyRepository propertyRepository;

    public List<PropertyResponse> listProperties(UUID tenantId) {
        log.debug("Listing properties for tenant {}", tenantId);
        return propertyRepository.findAllByTenantId(tenantId).stream()
                .map(PropertyResponse::from)
                .toList();
    }

    public List<PropertyResponse> listMyProperties(UUID tenantId, UUID agentId) {
        return propertyRepository.findAllByTenantIdAndAssignedAgentId(tenantId, agentId).stream()
                .map(PropertyResponse::from)
                .toList();
    }

    public PropertyResponse getProperty(UUID tenantId, UUID propertyId) {
        return PropertyResponse.from(findOrThrow(tenantId, propertyId));
    }

    @Transactional
    public PropertyResponse createProperty(UUID tenantId, UUID agentId, CreatePropertyRequest request) {
        log.info("Creating property '{}' for tenant {}", request.title(), tenantId);
        var property = Property.builder()
                .tenantId(tenantId)
                .title(request.title())
                .description(request.description())
                .category(request.category())
                .price(request.price())
                .address(request.address())
                .city(request.city())
                .bedrooms(request.bedrooms())
                .bathrooms(request.bathrooms())
                .areaSqFt(request.areaSqFt())
                .ownerId(request.ownerId())
                .assignedAgentId(agentId)
                .build();
        return PropertyResponse.from(propertyRepository.save(property));
    }

    @Transactional
    public PropertyResponse updateProperty(UUID tenantId, UUID propertyId, UpdatePropertyRequest request) {
        log.info("Updating property {} for tenant {}", propertyId, tenantId);
        var property = findOrThrow(tenantId, propertyId);
        if (request.title() != null) property.setTitle(request.title());
        if (request.description() != null) property.setDescription(request.description());
        if (request.category() != null) property.setCategory(request.category());
        if (request.status() != null) property.setStatus(request.status());
        if (request.price() != null) property.setPrice(request.price());
        if (request.address() != null) property.setAddress(request.address());
        if (request.city() != null) property.setCity(request.city());
        if (request.bedrooms() != null) property.setBedrooms(request.bedrooms());
        if (request.bathrooms() != null) property.setBathrooms(request.bathrooms());
        if (request.areaSqFt() != null) property.setAreaSqFt(request.areaSqFt());
        if (request.ownerId() != null) property.setOwnerId(request.ownerId());
        if (request.assignedAgentId() != null) property.setAssignedAgentId(request.assignedAgentId());
        return PropertyResponse.from(propertyRepository.save(property));
    }

    @Transactional
    public void deleteProperty(UUID tenantId, UUID propertyId) {
        log.info("Deleting property {} for tenant {}", propertyId, tenantId);
        propertyRepository.delete(findOrThrow(tenantId, propertyId));
    }

    private Property findOrThrow(UUID tenantId, UUID propertyId) {
        return propertyRepository.findByIdAndTenantId(propertyId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Property", propertyId));
    }
}

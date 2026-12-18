package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateClientRequest;
import com.fms.hr_crm.tenant.model.dto.response.ClientResponse;
import com.fms.hr_crm.tenant.model.entity.Client;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ClientService {

    private final ClientRepository clientRepository;

    public List<ClientResponse> listClients(UUID tenantId) {
        log.debug("Listing clients for tenant {}", tenantId);
        return clientRepository.findAllByTenantId(tenantId).stream()
                .map(ClientResponse::from)
                .toList();
    }

    public List<ClientResponse> listMyClients(UUID tenantId, UUID agentId) {
        return clientRepository.findAllByTenantIdAndAssignedAgentId(tenantId, agentId).stream()
                .map(ClientResponse::from)
                .toList();
    }

    public ClientResponse getClient(UUID tenantId, UUID clientId) {
        return ClientResponse.from(findOrThrow(tenantId, clientId));
    }

    @Transactional
    public ClientResponse createClient(UUID tenantId, UUID agentId, CreateClientRequest request) {
        log.info("Creating client for tenant {}, agent {}", tenantId, agentId);
        var client = Client.builder()
                .tenantId(tenantId)
                .firstName(request.firstName())
                .lastName(request.lastName())
                .email(request.email())
                .phone(request.phone())
                .leadId(request.leadId())
                .assignedAgentId(agentId)
                .build();
        return ClientResponse.from(clientRepository.save(client));
    }

    @Transactional
    public void deleteClient(UUID tenantId, UUID clientId) {
        log.info("Deleting client {} for tenant {}", clientId, tenantId);
        clientRepository.delete(findOrThrow(tenantId, clientId));
    }

    private Client findOrThrow(UUID tenantId, UUID clientId) {
        return clientRepository.findByIdAndTenantId(clientId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Client", clientId));
    }
}

package com.fms.hr_crm.platform.account;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AccountRequestRepository extends JpaRepository<AccountRequest, UUID> {

    List<AccountRequest> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    boolean existsByTenantIdAndTypeAndStatusIn(UUID tenantId, AccountRequestType type,
                                               Collection<AccountRequestStatus> statuses);

    Page<AccountRequest> findAllByStatusIn(Collection<AccountRequestStatus> statuses, Pageable pageable);
}

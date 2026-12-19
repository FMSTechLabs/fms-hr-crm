package com.fms.hr_crm.platform.account;

import com.fms.hr_crm.common.api.platform.TenantAccountApi.AccountRequestView;
import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.dto.AccountRequestResponse;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Customers' requests to the platform team (support, data export, cancellation): raised from the tenant's account
 * area, handled by platform staff. Each change is written to the tenant's audit history.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AccountRequestService {

    private static final EnumSet<AccountRequestStatus> OPEN =
            EnumSet.of(AccountRequestStatus.OPEN, AccountRequestStatus.IN_PROGRESS);

    private final AccountRequestRepository repository;
    private final TenantRepository tenantRepository;
    private final ApplicationEventPublisher publisher;

    /** Raises a request for this tenant. Only one data export and one cancellation may be open at a time. */
    @Transactional
    public AccountRequestView create(UUID tenantId, String requestedBy, String type, String subject, String message) {
        var requestType = parseType(type);
        if (requestType != AccountRequestType.SUPPORT
                && repository.existsByTenantIdAndTypeAndStatusIn(tenantId, requestType, OPEN)) {
            throw new IllegalStateException("There is already an open " + readable(requestType)
                    + " request. Our team will be in touch about it.");
        }
        var title = subject == null || subject.isBlank() ? defaultSubject(requestType) : subject.trim();
        if (requestType == AccountRequestType.SUPPORT && (subject == null || subject.isBlank())) {
            throw new IllegalArgumentException("Please give your request a subject");
        }
        var request = new AccountRequest();
        request.setTenantId(tenantId);
        request.setType(requestType);
        request.setSubject(limit(title, 200));
        request.setMessage(message == null || message.isBlank() ? null : limit(message.trim(), 4000));
        request.setRequestedBy(requestedBy);
        request = repository.save(request);
        log.info("Tenant {} raised a {} request ({})", tenantId, requestType, request.getId());
        audit(tenantId, requestedBy, AuditAction.ACCOUNT_REQUEST_CREATED,
                readable(requestType) + " request: " + request.getSubject());
        return view(request);
    }

    /** The customer takes back one of their open requests. */
    @Transactional
    public AccountRequestView withdraw(UUID tenantId, UUID requestId, String actor) {
        var request = repository.findById(requestId)
                .filter(r -> r.getTenantId().equals(tenantId))
                .orElseThrow(() -> new IllegalArgumentException("Request not found"));
        if (!request.getStatus().isOpen()) {
            throw new IllegalStateException("This request is already closed");
        }
        request.setStatus(AccountRequestStatus.WITHDRAWN);
        request.setResolvedAt(LocalDateTime.now());
        log.info("Tenant {} withdrew request {}", tenantId, requestId);
        audit(tenantId, actor, AuditAction.ACCOUNT_REQUEST_UPDATED,
                readable(request.getType()) + " request withdrawn: " + request.getSubject());
        return view(repository.save(request));
    }

    /** One tenant's requests, newest first. */
    @Transactional(readOnly = true)
    public List<AccountRequestView> forTenant(UUID tenantId) {
        return repository.findAllByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(AccountRequestService::view).toList();
    }

    /** Every tenant's requests for platform staff, oldest open ones first when {@code openOnly}. */
    @Transactional(readOnly = true)
    public Page<AccountRequestResponse> forPlatform(boolean openOnly, int page, int size) {
        var statuses = openOnly ? OPEN : EnumSet.allOf(AccountRequestStatus.class);
        var sort = openOnly ? Sort.by("createdAt").ascending() : Sort.by("createdAt").descending();
        return repository.findAllByStatusIn(statuses, PageRequest.of(page, Math.min(size, 100), sort))
                .map(r -> AccountRequestResponse.from(r,
                        tenantRepository.findById(r.getTenantId()).map(t -> t.getName()).orElse("")));
    }

    /** Platform staff move a request on: IN_PROGRESS or RESOLVED, with a note the customer sees. */
    @Transactional
    public AccountRequestResponse handle(UUID requestId, String status, String note, String actor) {
        var request = repository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found"));
        var next = parseStatus(status);
        if (next != AccountRequestStatus.IN_PROGRESS && next != AccountRequestStatus.RESOLVED) {
            throw new IllegalArgumentException("A request can be moved to IN_PROGRESS or RESOLVED");
        }
        if (!request.getStatus().isOpen()) {
            throw new IllegalStateException("This request is already closed");
        }
        request.setStatus(next);
        request.setHandledBy(actor);
        if (note != null && !note.isBlank()) {
            request.setResolutionNote(limit(note.trim(), 2000));
        }
        if (next == AccountRequestStatus.RESOLVED) {
            request.setResolvedAt(LocalDateTime.now());
        }
        request = repository.save(request);
        log.info("Request {} of tenant {} is now {} (by {})", requestId, request.getTenantId(), next, actor);
        audit(request.getTenantId(), actor, AuditAction.ACCOUNT_REQUEST_UPDATED,
                readable(request.getType()) + " request " + next.name().toLowerCase(Locale.ROOT).replace('_', ' ')
                        + ": " + request.getSubject());
        var name = tenantRepository.findById(request.getTenantId()).map(t -> t.getName()).orElse("");
        return AccountRequestResponse.from(request, name);
    }

    static AccountRequestView view(AccountRequest r) {
        return new AccountRequestView(r.getId(), r.getType().name(), r.getStatus().name(), r.getSubject(),
                r.getMessage(), r.getRequestedBy(), r.getResolutionNote(), r.getCreatedAt(), r.getResolvedAt());
    }

    private void audit(UUID tenantId, String actor, AuditAction action, String details) {
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor, action, details));
    }

    private static AccountRequestType parseType(String type) {
        try {
            return AccountRequestType.valueOf(type == null ? "" : type.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown request type: " + type);
        }
    }

    private static AccountRequestStatus parseStatus(String status) {
        try {
            return AccountRequestStatus.valueOf(status == null ? "" : status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown status: " + status);
        }
    }

    private static String defaultSubject(AccountRequestType type) {
        return switch (type) {
            case DATA_EXPORT -> "Export of our data";
            case CANCELLATION -> "Close our account";
            case SUPPORT -> "Support request";
        };
    }

    private static String readable(AccountRequestType type) {
        return switch (type) {
            case DATA_EXPORT -> "Data export";
            case CANCELLATION -> "Cancellation";
            case SUPPORT -> "Support";
        };
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}

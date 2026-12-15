package com.fms.hr_crm.auth.api;

import com.fms.hr_crm.auth.access.SessionAccessService;
import com.fms.hr_crm.common.api.auth.SessionAccessApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** In-process implementation of {@link SessionAccessApi} for every module's security filter. */
@Service
@RequiredArgsConstructor
public class SessionAccessApiAdapter implements SessionAccessApi {

    private final SessionAccessService sessionAccessService;

    @Override
    public boolean isAccessAllowed(UUID sessionId) {
        return sessionId != null && sessionAccessService.isAccessAllowed(sessionId);
    }
}

package com.fms.hr_crm.tenant.voice.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Where a provider's webhook goes: the random key in the public webhook URL points at one tenant and one provider
 * configuration. Lives in the module's shared schema because a webhook arrives before any tenant is known.
 */
@Entity
@Table(schema = TenantSchema.NAME, name = "voice_webhook_routes")
@Getter
@Setter
@NoArgsConstructor
public class VoiceWebhookRoute {

    @Id
    @Column(name = "route_key")
    private UUID routeKey;

    @Column(nullable = false)
    private UUID tenantId;

    @Column(nullable = false, unique = true)
    private UUID configId;

    @Column(nullable = false)
    private Instant createdAt;
}

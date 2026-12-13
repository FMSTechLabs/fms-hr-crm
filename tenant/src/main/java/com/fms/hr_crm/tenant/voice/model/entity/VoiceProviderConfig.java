package com.fms.hr_crm.tenant.voice.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;

import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import com.fms.hr_crm.tenant.voice.model.enums.CallerNumberPurpose;
import com.fms.hr_crm.tenant.voice.model.enums.TelephonyProvider;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

/** A tenant's account with one AI voice provider. Holds references to secrets, never the secrets. */
@Entity
@Table(schema = TenantSchema.NAME, name = "voice_provider_configs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoiceProviderConfig extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_type", nullable = false)
    private ProviderType providerType;

    @Enumerated(EnumType.STRING)
    @Column(name = "telephony_provider")
    private TelephonyProvider telephonyProvider;

    @Column(name = "base_url")
    private String baseUrl;

    @Column(name = "credential_ref")
    private String credentialRef;

    @Column(name = "webhook_secret_ref")
    private String webhookSecretRef;

    @Column(name = "provider_agent_id")
    private String providerAgentId;

    @Column(name = "from_number")
    private String fromNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "caller_number_purpose")
    private CallerNumberPurpose callerNumberPurpose;

    @Column(name = "settings_json", columnDefinition = "TEXT")
    private String settingsJson;

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = false;

    @Column(name = "is_default", nullable = false)
    @Builder.Default
    private boolean defaultConfig = false;

    @Column(name = "max_concurrent_calls", nullable = false)
    @Builder.Default
    private int maxConcurrentCalls = 5;

    @Column(name = "requests_per_second", nullable = false)
    @Builder.Default
    private int requestsPerSecond = 5;

    @Column(name = "connect_timeout_ms", nullable = false)
    @Builder.Default
    private int connectTimeoutMs = 3000;

    @Column(name = "read_timeout_ms", nullable = false)
    @Builder.Default
    private int readTimeoutMs = 10000;
}

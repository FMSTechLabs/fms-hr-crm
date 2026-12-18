package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.billing.dto.BillingSettingsDto;
import com.fms.hr_crm.platform.billing.dto.TaxRuleDto;
import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** The billing settings and tax rules platform staff edit. Settings start from {@link BillingProperties}. */
@Service
@RequiredArgsConstructor
@Slf4j
public class BillingSettingsService {

    private final BillingSettingsRepository settingsRepository;
    private final TaxRuleRepository taxRuleRepository;
    private final BillingProperties properties;
    private final ApplicationEventPublisher publisher;

    /** The settings, created from the configured defaults the first time. */
    @Transactional
    public BillingSettings current() {
        return settingsRepository.findById(BillingSettings.ID).orElseGet(this::createDefaults);
    }

    private BillingSettings createDefaults() {
        var s = new BillingSettings();
        s.setUpiId(properties.upiId());
        s.setPayeeName(properties.payeeName());
        s.setSellerName(properties.sellerName());
        s.setSellerAddress(properties.sellerAddress());
        s.setSellerTaxId(properties.sellerTaxId());
        if (properties.graceDays() != null) s.setGraceDays(properties.graceDays());
        if (properties.expireAfterDays() != null) s.setExpireAfterDays(properties.expireAfterDays());
        if (properties.renewalNoticeDays() != null) s.setRenewalNoticeDays(properties.renewalNoticeDays());
        if (properties.trialNoticeDays() != null) s.setTrialNoticeDays(properties.trialNoticeDays());
        if (properties.invoicePrefix() != null && !properties.invoicePrefix().isBlank()) {
            s.setInvoicePrefix(properties.invoicePrefix());
        }
        try {
            var saved = settingsRepository.saveAndFlush(s);
            log.info("Billing settings created from the configured defaults");
            return saved;
        } catch (DataIntegrityViolationException e) {
            return settingsRepository.findById(BillingSettings.ID).orElseThrow();
        }
    }

    @Transactional(readOnly = true)
    public BillingSettingsDto view() {
        return BillingSettingsDto.from(settingsRepository.findById(BillingSettings.ID).orElseGet(BillingSettings::new));
    }

    @Transactional
    public BillingSettingsDto update(BillingSettingsDto request, String actor) {
        var s = current();
        s.setUpiId(blankToNull(request.upiId()));
        s.setPayeeName(blankToNull(request.payeeName()));
        s.setQrEnabled(request.qrEnabled());
        s.setGraceDays(request.graceDays());
        s.setExpireAfterDays(request.expireAfterDays());
        s.setRenewalNoticeDays(request.renewalNoticeDays());
        s.setTrialNoticeDays(request.trialNoticeDays());
        s.setInvoicePrefix(request.invoicePrefix().trim().toUpperCase(Locale.ROOT));
        s.setSellerName(blankToNull(request.sellerName()));
        s.setSellerAddress(blankToNull(request.sellerAddress()));
        s.setSellerTaxId(blankToNull(request.sellerTaxId()));
        s.setUpdatedAt(LocalDateTime.now());
        s.setUpdatedBy(actor);
        log.info("Billing settings updated by {}", actor);
        publisher.publishEvent(new PlatformAuditEvent(this, null, actor, AuditAction.BILLING_SETTINGS_UPDATED,
                "UPI " + s.getUpiId() + ", grace " + s.getGraceDays() + " days, prefix " + s.getInvoicePrefix()));
        return BillingSettingsDto.from(settingsRepository.save(s));
    }

    @Transactional(readOnly = true)
    public List<TaxRuleDto> taxRules() {
        return taxRuleRepository.findAllByOrderByCountryAsc().stream().map(TaxRuleDto::from).toList();
    }

    /** Replaces every tax rule with these (one per country). */
    @Transactional
    public List<TaxRuleDto> replaceTaxRules(List<TaxRuleDto> rules, String actor) {
        var countries = new HashSet<String>();
        for (var r : rules) {
            if (!countries.add(r.country().trim().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Two tax rules for " + r.country());
            }
        }
        taxRuleRepository.deleteAllInBatch();
        taxRuleRepository.flush();
        for (var r : rules) {
            var rule = new TaxRule();
            rule.setCountry(r.country().trim());
            rule.setTaxName(r.taxName().trim());
            rule.setRate(r.rate().setScale(2, RoundingMode.HALF_UP));
            taxRuleRepository.save(rule);
        }
        log.info("Tax rules replaced by {} ({} rules)", actor, rules.size());
        publisher.publishEvent(new PlatformAuditEvent(this, null, actor, AuditAction.BILLING_SETTINGS_UPDATED,
                "Tax rules: " + rules.stream().map(r -> r.country() + " " + r.taxName() + " " + r.rate() + "%").toList()));
        return taxRules();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

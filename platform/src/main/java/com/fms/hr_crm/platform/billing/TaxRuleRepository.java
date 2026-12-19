package com.fms.hr_crm.platform.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaxRuleRepository extends JpaRepository<TaxRule, UUID> {

    Optional<TaxRule> findByCountryIgnoreCase(String country);

    List<TaxRule> findAllByOrderByCountryAsc();
}

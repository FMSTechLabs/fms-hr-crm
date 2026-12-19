package com.fms.hr_crm.platform.billing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Invoice numbers like {@code INV-2026-00001}: per year, without gaps, never reused. */
@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceNumbers {

    private final InvoiceCounterRepository repository;

    /** The next number; runs inside the caller's transaction so a rolled-back invoice gives its number back. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String next(String prefix, int year) {
        var counter = repository.findWithLockByYear(year).orElseGet(() -> repository.saveAndFlush(new InvoiceCounter(year)));
        counter.setLastNumber(counter.getLastNumber() + 1);
        repository.save(counter);
        var number = String.format("%s-%d-%05d", prefix, year, counter.getLastNumber());
        log.debug("Invoice number {} issued", number);
        return number;
    }
}

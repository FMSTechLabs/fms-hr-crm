package com.fms.hr_crm.platform.billing;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface InvoiceCounterRepository extends JpaRepository<InvoiceCounter, Integer> {

    /** The year's counter, locked until the transaction ends so two invoices never get one number. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InvoiceCounter> findWithLockByYear(Integer year);
}

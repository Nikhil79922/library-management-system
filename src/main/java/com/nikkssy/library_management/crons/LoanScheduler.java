package com.nikkssy.library_management.crons;

import com.nikkssy.library_management.services.impl.BookLoanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class LoanScheduler {

    private final BookLoanService bookLoanService;

    /** Reads work out lateness from the due date themselves; this keeps the stored status honest. */
    @Scheduled(fixedDelay = 600_000)
    public void markOverdueLoans() {

        int count = bookLoanService.markOverdueLoans();

        if (count > 0) {
            log.info("Marked {} loans as overdue", count);
        }
    }
}

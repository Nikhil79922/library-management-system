package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.entity.BookLoan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BookLoanRepository extends JpaRepository<BookLoan, Long> ,
                                            JpaSpecificationExecutor<BookLoan>{


}

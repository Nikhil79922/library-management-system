package com.nikkssy.library_management.dto.bookLoan.request;
import jakarta.validation.constraints.Size;

public record ReturnBookLoanRequest(

        @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
        String notes

) {}

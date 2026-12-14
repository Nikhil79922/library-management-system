package com.nikkssy.library_management.services;

import com.nikkssy.library_management.config.library.LibraryProperties;
import com.nikkssy.library_management.entity.Book;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;
import com.nikkssy.library_management.entity.enums.FineType;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.PaymentType;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

final class TestData {

    private TestData() {
    }

    static LibraryProperties properties() {
        return new LibraryProperties(
                new LibraryProperties.Loans(2, 7),
                new LibraryProperties.Fines(new BigDecimal("5.00"), new BigDecimal("500.00")),
                new LibraryProperties.Payments(Duration.ofMinutes(30), Duration.ofHours(24))
        );
    }

    static Users user(long id) {
        Users user = new Users();
        user.setId(id);
        user.setFullName("Member " + id);
        return user;
    }

    static BookLoan loan(BookLoanStatus status, int total, int available) {

        Book book = new Book();
        book.setId(3L);
        book.setTitle("Middlemarch");
        book.setTotalCopies(total);
        book.setAvailableCopies(available);

        BookLoan loan = new BookLoan();
        loan.setId(9L);
        loan.setUser(user(2));
        loan.setBook(book);
        loan.setStatus(status);
        loan.setType(BookLoanType.CHECKOUT);
        loan.setCheckoutDate(Instant.now().minus(Duration.ofDays(3)));
        loan.setLoanDurationDays(14);
        loan.setDueDate(loan.getCheckoutDate().plus(Duration.ofDays(14)));
        loan.setRenewalCount(0);
        loan.setMaxRenewalCount(2);
        return loan;
    }

    static Fine fine(long id, String amount) {
        Fine fine = new Fine();
        fine.setId(id);
        fine.setUser(user(2));
        fine.setBookLoan(loan(BookLoanStatus.LOST, 4, 3));
        fine.setType(FineType.LOST);
        fine.setAmount(new BigDecimal(amount));
        return fine;
    }

    static Payment payment(long id, String amount, PaymentStatus status) {
        Payment payment = new Payment();
        payment.setId(id);
        payment.setUser(user(2));
        payment.setPaymentType(PaymentType.FINE);
        payment.setPaymentGateway(PaymentGateways.RAZORPAY);
        payment.setPaymentStatus(status);
        payment.setAmount(new BigDecimal(amount));
        payment.setCurrency("INR");
        payment.setTransactionId("TXN-" + id);
        payment.setGatewayPaymentLinkId("plink_" + id);
        return payment;
    }
}

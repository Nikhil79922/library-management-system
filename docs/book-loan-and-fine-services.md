# BookLoan, Fine and Fine Payment: Complete Details

Package root: `com.nikkssy.library_management`
Stack: Spring Boot 4 (jakarta.*), Java 21, PostgreSQL, Spring Data JPA, Spring Security (JWT), springdoc OpenAPI, Lombok. Mappers are hand-written `@Component` classes (no MapStruct). Currency is INR.

---

## Contents

1. [File inventory](#1-file-inventory)
2. [Overview and dependencies](#2-overview-and-dependencies)
3. [Data model](#3-data-model)
4. [Policy constants](#4-policy-constants)
5. [BookLoanService](#5-bookloanservice)
6. [FineService](#6-fineservice)
7. [PaymentService changes](#7-paymentservice-changes)
8. [Online fine payment](#8-online-fine-payment)
9. [REST endpoints](#9-rest-endpoints)
10. [DTOs](#10-dtos)
11. [Repositories](#11-repositories)
12. [Mappers](#12-mappers)
13. [Swagger and OpenApiConfig](#13-swagger-and-openapiconfig)
14. [Security rules](#14-security-rules)
15. [Error catalogue](#15-error-catalogue)
16. [Transactions and locking](#16-transactions-and-locking)
17. [Database changes](#17-database-changes)
18. [Changes needed in files not shared](#18-changes-needed-in-files-not-shared)
19. [Assumptions](#19-assumptions)
20. [Test checklist](#20-test-checklist)
21. [Known gaps](#21-known-gaps)

---

## 1. File inventory

Status: **New** (did not exist), **Changed** (existing file updated), **Same** (as it was). A second table lists what was added when the known gaps of section 21 were closed.

| File | Status | Purpose |
|---|---|---|
| `entity/BookLoan.java` | Changed | `isOverdue()` now checks status, `copyWrittenOff`. No fine fields |
| `entity/Fine.java` | New | Fine entity with payment link, settlement source, amounts paid and refunded, waiver reason and settling admin |
| `entity/enums/BookLoanStatus.java` | Same | `CHECKED_OUT`, `RETURNED`, `OVERDUE`, `LOST`, `DAMAGED` |
| `entity/enums/BookLoanType.java` | Same | `CHECKOUT`, `RENEWAL`, `RETURN` |
| `entity/enums/BookCondition.java` | New | `GOOD`, `DAMAGED` |
| `entity/enums/FineType.java` | New | `OVERDUE`, `DAMAGE`, `LOST` |
| `entity/enums/FineStatus.java` | New | `PENDING`, `PAID`, `WAIVED` |
| `entity/enums/FineSettlementSource.java` | New | `ADMIN_DESK`, `ONLINE_PAYMENT`, `ADMIN_WAIVER` |
| `entity/enums/PaymentType.java` | Changed | Added `FINE` |
| `entity/Payment.java` | Changed | `subscription` is nullable, `refundedAmount` |
| `repository/FineRepository.java` | New | Fine queries, locks, entity graphs |
| `repository/PaymentRepository.java` | Changed | Added `findByPaymentType`, `findByIdForUpdate`, stale payment queries |
| `repository/BookLoanRepository.java` | Changed | `ACTIVE_STATUSES`, overdue count conditions, `markOverdue` |
| `repository/specification/BookLoanSpecifications.java` | Changed | `overdue()` conditions, status filter decided by the due date |
| `dto/bookLoan/request/ReturnBookLoanRequest.java` | Changed | `condition`, `damageFine` |
| `dto/bookLoan/request/MarkLostRequest.java` | New | Lost report |
| `dto/fine/request/CreateFinePaymentRequest.java` | New | Pay fines online, in full or one in part |
| `dto/fine/response/FineResponse.java` | New | Fine output |
| `dto/fine/response/FineSummaryResponse.java` | New | Pending total and count |
| `mapper/FineMapper.java` | New | Fine to response |
| `mapper/PaymentMapper.java` | Changed | Added `toFinePaymentEntity` |
| `services/impl/BookLoanService.java` | Changed | Added `markAsLost`, `markAsFound`, `markOverdueLoans`, new `checkInBook` signature |
| `services/impl/FineService.java` | New | Fine service interface |
| `services/impl/PaymentService.java` | Changed | Added `createFinePaymentOrder`, `getAllPayments(type, pageable)` |
| `services/businessLogic/BookLoanServiceImpl.java` | Changed | Fines, damaged return, lost, found, validation |
| `services/businessLogic/FineServiceImpl.java` | New | Fine logic |
| `services/businessLogic/payment/PaymentServiceImpl.java` | Changed | Fine payments, late confirmations, stale payments |
| `controllers/BookLoanController/BookLoanController.java` | Changed | Rules in Swagger, `@Tag` removed |
| `controllers/BookLoanController/AdminBookLoanController.java` | Changed | `/lost`, `/found`, condition docs, `@Tag` removed |
| `controllers/FineController/FineController.java` | New | Member fines, history, policy and payment |
| `controllers/FineController/AdminFineController.java` | New | Admin fines |
| `config/OpenApiConfig.java` | Changed | Four new modules |
| `controllers/paymentController/AdminPaymentController.java` | Changed | `paymentType` filter, refunds |
| Razorpay and Stripe strategies | Changed | Refund, follow up on a refund, look up and close a payment page. Neither reads the subscription |

Added when the gaps were closed:

| File | Purpose |
|---|---|
| `config/library/LibraryProperties.java`, `LibraryConfig.java` | Loan, fine and payment policy (section 4) |
| `config/SchedulingConfig.java` | `@EnableScheduling`. Turned off with `app.scheduling.enabled=false` |
| `crons/LoanScheduler.java` | Stores `OVERDUE` on late loans, every 10 minutes |
| `crons/RefundScheduler.java` | Sends queued refunds to the gateways, every minute, and follows up on the accepted ones, every hour |
| `crons/PaymentScheduler.java` (changed) | Settles payments that were never finished, and releases memberships nobody paid for, every minute |
| `services/helper/fines/OverdueFineCalculator.java` | The late fine formula, used for recorded fines and estimates |
| `entity/FinePayment.java`, `repository/FinePaymentRepository.java` | Every payment made or started for a fine (table `fine_payments`) |
| `entity/PaymentRefund.java`, `repository/PaymentRefundRepository.java` | Refunds (table `payment_refunds`) |
| `entity/enums/RefundMethod.java`, `RefundStatus.java` | How money goes back, and how far it got |
| `services/impl/RefundService.java`, `services/businessLogic/payment/RefundServiceImpl.java` | Refunds |
| `dto/bookLoan/request/FoundBookRequest.java` | A lost book was found |
| `dto/fine/request/PayFineRequest.java`, `WaiveFineRequest.java`, `RefundFineRequest.java` | Desk payment, waiver, refund |
| `dto/fine/response/FinePaymentResponse.java`, `FineHistoryResponse.java`, `FinePolicyResponse.java` | History and policy output |
| `dto/refund/response/RefundResponse.java` | Refund output |
| `dto/payment/RefundCommand.java`, `GatewayRefund.java`, `PaymentPage.java`, `StalePayment.java` | Passed between services, strategies and jobs |
| `mapper/RefundMapper.java` | Refund to response |
| `docs/sql/loan-fine-gaps.sql` | Migration (section 17) |
| `src/test/java/.../services/`, `crons/` | Unit tests for the fine, payment and refund rules |

---

## 2. Overview and dependencies

| Service | Responsibility |
|---|---|
| `BookLoanService` (`BookLoanServiceImpl`) | Checkout, renewal, return (good or damaged), lost and found, loan queries |
| `FineService` (`FineServiceImpl`) | Recording fines, settling them (desk, waiver or online, whole or in parts), fine queries, history, summaries, payment support |
| `PaymentService` (`PaymentServiceImpl`) | Existing gateway flow (Razorpay, Stripe). Now also creates payments for fines and settles them |
| `RefundService` (`RefundServiceImpl`) | Queues refunds, sends them to the gateways and follows them until they arrive, lists them, retries them or marks them as done |

**Dependency direction (one way only):**

```
BookLoanServiceImpl ──► FineService
PaymentServiceImpl  ──► FineService, RefundService
FineServiceImpl     ──► RefundService
RefundServiceImpl   ──► PaymentStrategyResolver
FineController      ──► FineService, PaymentService
```

`FineServiceImpl` must never inject `BookLoanService` or `PaymentService`. It uses only the `Payment` entity and the `PaymentStatus` enum. `RefundServiceImpl` must never inject any of the other three.

**Core business rule:** a member with any `PENDING` fine cannot check out or renew. The fine must be paid in full (desk or online) or waived first.

**Scheduled jobs** (`crons` package):

| Job | Every | What it does |
|---|---|---|
| `SubscriptionScheduler` | 30 seconds | Deactivates expired subscriptions |
| `PaymentScheduler` | 1 minute | Settles payments that were never finished, and releases memberships nobody paid for (section 7.4) |
| `RefundScheduler` | 1 minute | Sends queued refunds (section 6.9) |
| `RefundScheduler` | 1 hour | Asks the gateways about refunds they have accepted but not finished (section 6.9) |
| `LoanScheduler` | 10 minutes | Stores `OVERDUE` on late loans (section 5.7) |

No class had `@EnableScheduling` before, so none of these jobs ever ran: the stale payment job and the expired subscription job were written but did nothing. `SchedulingConfig` now turns them on. **The first start after upgrading checks every old unfinished payment with its gateway, confirms the ones that were paid, cancels the rest, and deactivates every expired subscription.** Set `app.scheduling.enabled=false` to switch all jobs off, for example in tests.

---

## 3. Data model

### 3.1 `BookLoan` (table `books_loan`)

| Field | Type | Notes |
|---|---|---|
| `id` | Long | Identity |
| `user` | `Users` | Lazy, required, FK `fk_bookloan_user` |
| `book` | `Book` | Lazy, required, FK `fk_bookloan_book` |
| `type` | `BookLoanType` | Required. The last thing that happened: `CHECKOUT`, then `RENEWAL` on renew and `RETURN` on return or found. A loan reported lost keeps the type it had |
| `status` | `BookLoanStatus` | Required. A job stores `OVERDUE` (section 5.7) |
| `checkoutDate` | Instant | `@PastOrPresent` |
| `loanDurationDays` | Integer | `@Min(5) @Max(50)`, plus DB `CHECK` |
| `dueDate` | Instant | Must equal `checkoutDate + loanDurationDays` |
| `actualReturnDate` | Instant | Set on return, and when a lost book is found. **Not** set for lost books |
| `renewalCount` | Integer | `>= 0`, default 0 |
| `maxRenewalCount` | Integer | `>= 0`, default 0 |
| `notes` | String(1000) | Appended to, never overwritten |
| `copyWrittenOff` | boolean | True once this loan took its copy off the book's `totalCopies` (damaged or lost). Loans closed before this existed stay false, so finding one of those books never adds a copy that was never removed |

Indexes: `user_id`, `book_id`, `status`, `due_date`, `(user_id, status)`.
DB check: `loan_duration_days BETWEEN 5 AND 50 AND renewal_count >= 0 AND max_renewal_count >= 0 AND renewal_count <= max_renewal_count`.

Bean Validation rules (`@AssertTrue`): due date after checkout date, return date not before checkout date, renewal count not above max, due date equals checkout plus duration.

Derived (not stored):

- `isOverdue()`: true only when status is `CHECKED_OUT` or `OVERDUE`, there is no return date, and now is after `dueDate`. `RETURNED`, `LOST` and `DAMAGED` loans are never overdue.
- `getOverdueDays()`: whole days past the due date, or 0 when not overdue.

`Book.totalCopies` may now be 0, once every copy has been lost or damaged. A new book still needs at least 1.

### 3.2 `Fine` (table `fines`)

| Field | Type | Notes |
|---|---|---|
| `id` | Long | Identity |
| `user` | `Users` | Lazy, required, FK `fk_fine_user` |
| `bookLoan` | `BookLoan` | Lazy, required, FK `fk_fine_book_loan` |
| `type` | `FineType` | Required, length 20 |
| `amount` | BigDecimal(10,2) | `@Positive`, DB `CHECK (amount > 0)`. Never changes after creation |
| `status` | `FineStatus` | Required, default `PENDING` |
| `reason` | String(500) | Why the fine was made. Optional |
| `paidAmount` | BigDecimal(10,2) | Paid so far, default 0. The fine is settled once it reaches `amount` |
| `refundedAmount` | BigDecimal(10,2) | Given back so far, default 0 |
| `waiverReason` | String(500) | Why an admin waived it |
| `settledBy` | `Users` | Lazy, nullable, FK `fk_fine_settled_by`. The admin who took the last payment or waived it. Null when paid online |
| `settledDate` | Instant | Set when paid in full or waived |
| `settlementSource` | `FineSettlementSource` | `ADMIN_DESK`, `ONLINE_PAYMENT`, `ADMIN_WAIVER`. Null while pending |
| `payment` | `Payment` | Lazy, nullable, FK `fk_fine_payment`. Latest online payment attempt |

Constraints and indexes:

- Unique `uk_fine_loan_type (book_loan_id, type)`: at most one fine of each type per loan. A double click or retry cannot create a duplicate.
- Indexes: `(user_id, status)`, `status`, `book_loan_id`, `payment_id`.
- "No fine" is the absence of a row. There is no `NONE` status.
- `isSettlementValid()` (`@AssertTrue`): a `PENDING` fine has no `settledDate` and no `settlementSource`. A `PAID` or `WAIVED` fine has both.
- `isPaidAmountValid()` (`@AssertTrue`): `paidAmount` is between 0 and `amount`.

Derived (not stored):

- `getOutstanding()`: what is still owed. `amount - paidAmount` while `PENDING`, otherwise 0.
- `getCollected()`: what was paid. A fine marked `PAID` before part payments existed has no `paidAmount`, so its whole `amount` counts.
- `getRefundable()`: what could still be given back. `collected - refundedAmount`, or 0 while `PENDING`.

### 3.3 Fine to Payment link

`Fine.payment` points to the **latest** payment attempt, or once the fine is paid online to the payment that finished it. One payment can cover many fines (a "pay all" payment), so many fines point to one payment. Every attempt is kept in `fine_payments` (section 3.5).

- `Payment.paymentType = FINE` marks fine payments. Subscription payments stay `MEMBERSHIP`.
- `Payment.subscription` is null for fine payments.
- `Payment.amount` is what the linked fines owed when it was created, computed on the server. With a single fine it may be less, when the member chose to pay part of it.
- `Payment.refundedAmount` is the total of the refunds asked for on that payment, sent or not.
- If a payment is cancelled, expires or fails, the fines stay `PENDING`. A retry overwrites `Fine.payment` with the new attempt. The old `Payment` row and its `fine_payments` row stay.
- A fine is "in flight" when its latest payment is `PENDING` or `PROCESSING`.

### 3.4 Enums

| Enum | Values |
|---|---|
| `BookLoanStatus` | `CHECKED_OUT`, `RETURNED`, `OVERDUE`, `LOST`, `DAMAGED` |
| `BookLoanType` | `CHECKOUT`, `RENEWAL`, `RETURN` |
| `BookCondition` | `GOOD`, `DAMAGED` |
| `FineType` | `OVERDUE`, `DAMAGE`, `LOST` |
| `FineStatus` | `PENDING`, `PAID`, `WAIVED` |
| `FineSettlementSource` | `ADMIN_DESK`, `ONLINE_PAYMENT`, `ADMIN_WAIVER` |
| `PaymentType` | `MEMBERSHIP`, `FINE` (`FINE` is new) |
| `PaymentStatus` (existing) | `PENDING`, `PROCESSING`, `CONFIRMED`, `CANCELLED`, `EXPIRED`, `FAILED` |
| `RefundMethod` | `GATEWAY` (sent back the way it came), `DESK` (handed back by the admin, or sent back outside the app) |
| `RefundStatus` | `PENDING` (waiting for the job), `PROCESSING` (being sent, or accepted by the gateway and on its way), `COMPLETED` (sent back), `FAILED` (refused or outcome unknown, an admin deals with it) |

### 3.5 `FinePayment` (table `fine_payments`)

One payment, or attempt to pay, towards one fine. This is what makes part payments and a payment history possible.

| Field | Type | Notes |
|---|---|---|
| `fine` | `Fine` | Lazy, required, FK `fk_fine_payments_fine` |
| `payment` | `Payment` | Lazy, nullable, FK `fk_fine_payments_payment`. Null for money taken at the desk |
| `source` | `FineSettlementSource` | `ADMIN_DESK` or `ONLINE_PAYMENT` |
| `amount` | BigDecimal(10,2) | What this payment is meant to put towards the fine |
| `appliedAmount` | BigDecimal(10,2) | What it really paid off. 0 until the payment is confirmed |
| `refundedAmount` | BigDecimal(10,2) | How much of `appliedAmount` was given back |

Unique `uk_fine_payments_fine_payment (fine_id, payment_id)`. Indexes: `fine_id`, `payment_id`.

Fines settled before this table existed have no rows. The first refund of such a fine writes the missing row, and part 3 of the migration can fill in all of them.

### 3.6 `PaymentRefund` (table `payment_refunds`)

Money sent back to a member. `createdBy` is the admin who asked for it, or the member or null when it happened by itself.

| Field | Type | Notes |
|---|---|---|
| `user` | `Users` | Lazy, required, FK `fk_refund_user` |
| `payment` | `Payment` | Lazy, nullable, FK `fk_refund_payment`. The online payment it came from, null for money that was paid at the desk |
| `fine` | `Fine` | Lazy, nullable, FK `fk_refund_fine`. Null when a payment, or what was left of it, is returned because there was nothing to spend it on |
| `amount` | BigDecimal(12,2) | Above 0 |
| `method` | `RefundMethod` | Required. A `GATEWAY` refund becomes `DESK` when an admin marks it as done |
| `status` | `RefundStatus` | Required |
| `reason` | String(500) | Why |
| `gatewayRefundId` | String(150) | Set once the gateway accepted it, cleared if it fails after that |
| `failureReason` | String(1000) | What the gateway answered, when `FAILED` |
| `completedAt` | Instant | Set when `COMPLETED` |

Indexes: `status`, `payment_id`, `fine_id`, `user_id`.

---

## 4. Policy constants

Values that may change without a deploy are in `LibraryProperties`. Each has a default, so nothing is required in `application.yml`:

| Key | Default | Meaning |
|---|---|---|
| `app.library.loans.max-renewals` | 2 | Renewals per loan. Applies to new loans, a loan keeps the limit it was created with |
| `app.library.loans.renewal-extension-days` | 7 | Days added by a renewal |
| `app.library.fines.per-day` | 5.00 | Late fine per started day, Rs |
| `app.library.fines.max-overdue` | 500.00 | Cap on the late fine, Rs |
| `app.library.payments.pending-timeout` | 30m | When the stale job looks into a `PENDING` payment, and releases a membership nobody is paying for |
| `app.library.payments.processing-timeout` | 24h | When the stale job looks into a `PROCESSING` payment |
| `app.scheduling.enabled` | true | Turns every scheduled job on or off |

The values are validated at startup: a negative fee stops the application from starting. Members read them from `GET /api/fines/policy`.

Still constants:

| Constant | Value | Where |
|---|---|---|
| `MIN_LOAN_DAYS` / `MAX_LOAN_DAYS` | 5 / 50 | `BookLoanServiceImpl`. Also a DB `CHECK`, so changing it needs a migration |
| `MAX_NOTES_LENGTH` | 1000 | `BookLoanServiceImpl` |
| `SECONDS_PER_DAY` | 86 400 | `OverdueFineCalculator` |
| `BATCH_SIZE` | 20 refunds sent per run | `RefundServiceImpl` |
| `CHECK_SIZE` | 100 refunds followed up per run | `RefundServiceImpl` |
| `BATCH_SIZE` | 50 stale payments per run | `PaymentScheduler` |
| `INTERRUPTED_AFTER` | 10 minutes | `RefundServiceImpl`. A refund `PROCESSING` for longer without the gateway having accepted it becomes `FAILED` |
| Fine currency | `INR` | `PaymentMapper` |

**Overdue fine formula** (`OverdueFineCalculator`): `lateDays = ceil(secondsLate / 86400)`, then `min(perDay x lateDays, maxOverdue)`, scaled to 2 decimals. Any part of a day counts as a full day. Zero when on time. If the cap applies, the fine reason ends with "(fine capped)". The reason always shows the real number of late days, not the capped amount divided by the rate.

Damage and replacement charges are entered by the admin, not computed.

---

## 5. `BookLoanService`

### 5.1 Methods

| Method | Who | Purpose |
|---|---|---|
| `checkOutBook(CreateBookLoanRequest)` | Member | Check out for the logged-in user |
| `checkOutBookForUser(userId, CreateBookLoanRequest)` | Admin | Check out on behalf of a user (same rules) |
| `checkInBook(loanId, ReturnBookLoanRequest)` | Admin | Return a book, good or damaged. Body optional |
| `markAsLost(loanId, MarkLostRequest)` | Admin | Report a loan as lost |
| `markAsFound(loanId, FoundBookRequest)` | Admin | A lost book turned up. Body optional |
| `renewCheckOut(loanId)` | Member | Extend the due date, by 7 days unless configured otherwise |
| `getLoanById(loanId)` | Admin | Single loan |
| `getMyBookLoans(status, pageable)` | Member | Own loans, optional status filter |
| `getBookLoans(searchSpecification, pageable)` | Admin | Search all loans |
| `getUserBookLoans(userId, status, pageable)` | Admin | Loans of one user. 404 if the user does not exist |
| `getOverdueLoans(pageable)` | Admin | Loans past due and not returned |
| `markOverdueLoans()` | Job | Stores `OVERDUE` on loans past their due date |

### 5.2 Checkout rules (in order, first failure stops)

| # | Check | Failure |
|---|---|---|
| 1 | Duration between 5 and 50 days | 400 |
| 2 | User account enabled (own checkout: current user, row locked. Admin: by id) | 403 |
| 3 | Active subscription exists | 404 |
| 4 | Subscription valid (not expired) | 403 |
| 5 | No overdue loans | 403 |
| 6 | No `PENDING` fines | 403 |
| 7 | Book exists (row locked with `findByIdForUpdate`) | 404 |
| 8 | Book is active | 403 |
| 9 | `availableCopies > 0` | 403 |
| 10 | Same book not already checked out by this user | 403 |
| 11 | Active loans below the plan's `maxBooksAllowed` | 403 |

On success the loan is created as `CHECKED_OUT`, type `CHECKOUT`, with `maxRenewalCount` from the policy (2), `dueDate = now + requested days`, and `availableCopies` drops by 1. The `type` in the request is ignored and may be left out.

The cheap checks run before the book lock, so a rejected request never holds the lock. The lock stops two users from taking the last copy at the same time.

### 5.3 Return (`checkInBook`)

The loan row is locked. The loan must be `CHECKED_OUT` or `OVERDUE`, otherwise 400.

| Condition | Result |
|---|---|
| `GOOD` or omitted (also when the whole body is omitted) | Status `RETURNED`, copy restocked (`availableCopies + 1`). A `damageFine` in the request is rejected with 400 before anything changes |
| `DAMAGED` | `damageFine` above 0 required (400 otherwise). Status `DAMAGED`, copy **not** restocked and taken off the book's `totalCopies`, `DAMAGE` fine recorded |

In both cases, in this order:

1. `type` becomes `RETURN` and `actualReturnDate` is set to now.
2. An `OVERDUE` fine is recorded if the book is late.
3. Request notes are appended to the loan notes as `[Return] ...`.

For a damaged return the fine reason is the trimmed request notes, or "Book returned damaged" when no notes are given.

**Stock.** A damaged or lost copy is gone for good, so it comes off `totalCopies` and `copyWrittenOff` is set on the loan. It already left `availableCopies` at checkout. If an admin has since edited the counts so that no copy is out (`totalCopies = availableCopies`), there is nothing to take off and both stay as they are.

### 5.4 Lost (`markAsLost`)

The loan must be `CHECKED_OUT` or `OVERDUE`, otherwise 400. `replacementCharge` above 0 is required.

1. Record the `OVERDUE` fine up to now (accrual stops at the moment it is reported lost).
2. Record the `LOST` fine with the replacement charge. Reason is the trimmed notes, or "Book reported lost".
3. Set status `LOST`. The copy is **not** restocked and comes off the book's `totalCopies`. `actualReturnDate` stays null.
4. Append notes as `[Lost] ...`.

### 5.5 Found (`markAsFound`)

Reverses a lost report. The loan must be `LOST`, otherwise 400.

| Condition | Result |
|---|---|
| `GOOD` or omitted | Status `RETURNED`. The copy goes back on the shelf (`availableCopies + 1`), and back on `totalCopies` if this loan took it off. A `damageFine` is rejected with 400 |
| `DAMAGED` | `damageFine` above 0 required. Status `DAMAGED`, the copy stays written off, `DAMAGE` fine recorded (reason: the notes, or "Lost book found damaged") |

Then:

1. `type` becomes `RETURN` and `actualReturnDate` is set to now.
2. What is still owed of the `LOST` fine is waived, with the reason "Book found". If an online payment for it is in progress, the call fails with 400 and nothing changes.
3. With `refundReplacement = true`, what was already paid of it is refunded (section 6.9). Otherwise the money stays.
4. Notes are appended as `[Found] ...`.

The `OVERDUE` fine stays: the book really was late.

### 5.6 Renewal (`renewCheckOut`)

| # | Check | Failure |
|---|---|---|
| 1 | Loan belongs to the current user | 403 |
| 2 | Active subscription exists | 404 |
| 3 | Subscription valid | 403 |
| 4 | Status `CHECKED_OUT` and not overdue | 403 |
| 5 | No `PENDING` fines | 403 |
| 6 | `renewalCount < maxRenewalCount` | 403 |
| 7 | New duration (`current + 7`) at most 50 days | 400 |

On success: `loanDurationDays += 7`, `dueDate = checkoutDate + newDuration` (keeps the entity rule consistent), `renewalCount += 1`, `type = RENEWAL`. The 7 is `app.library.loans.renewal-extension-days`.

### 5.7 Overdue

`LoanScheduler` runs `markOverdueLoans()` every 10 minutes: every `CHECKED_OUT` loan past its due date becomes `OVERDUE`. Nothing depends on the job having run. Checkout, renewal, the overdue list and `isOverdue()` all look at the due date themselves.

The status filters are exact between two runs as well: `?status=OVERDUE` finds every loan past its due date whatever is stored, and `?status=CHECKED_OUT` only loans that are not late. No loan is in both. For at most 10 minutes a loan can therefore be listed under `OVERDUE` while its own `status` still says `CHECKED_OUT`, with `overdue` already true.

`BookLoanResponse.estimatedFine` is the late fine the member would get if the book came back now, `0.00` when the loan is not overdue. It uses the same calculator as the recorded fine, so the two always agree.

### 5.8 Notes handling

`appendNotes` adds `[Label] text` on a new line after any existing notes. If the merged text would exceed 1000 characters the call fails with 400 and nothing is saved.

### 5.9 Sorting

Allowed: `id`, `checkoutDate`, `dueDate`, `actualReturnDate`, `status`, `loanDurationDays`, `renewalCount`. Anything else returns 400 on all four list methods.

---

## 6. `FineService`

### 6.1 Methods

| Method | Who | Purpose |
|---|---|---|
| `recordFine(loan, type, amount, reason)` | Internal | Create a `PENDING` fine. Ignores null or non-positive amounts. 400 if that type already exists on the loan |
| `recordOverdueFine(loan, until)` | Internal | Compute the late fine and record it if above 0 |
| `hasPendingFines(userId)` | Internal | Used by checkout and renewal |
| `getPendingTotal(userId)` | Internal | What is still owed on pending fines, `0.00` when none |
| `lockPayableFines(userId, fineIds, payAllPending)` | Internal (payments) | Lock and validate fines for an online payment |
| `attachPayment(fines, payment)` | Internal (payments) | Link the fines to the new payment, one `fine_payments` row each |
| `settleFinesForPayment(payment)` | Internal (payments) | Put a confirmed payment towards its fines. Returns what is left over |
| `reverseLostFine(loan, refundPaid)` | Internal (loans) | A lost book was found: waive the rest, return what was paid if asked |
| `getMyFines(status, pageable)` | Member | Own fines |
| `getMyFineSummary()` | Member | Total, count, blocked flag |
| `getMyFineHistory(fineId)` | Member | Payments and refunds of one of their own fines. 403 for someone else's |
| `getPolicy()` | Member | Late fee, cap, renewal rules, payment time limit |
| `getFineById(fineId)` | Admin | Single fine |
| `getFines(status, pageable)` | Admin | All fines, optional status |
| `getUserFines(userId, status, pageable)` | Admin | Fines of one user. 404 if the user does not exist |
| `getUserFineSummary(userId)` | Admin | Summary of one user. 404 if the user does not exist |
| `getLoanFines(loanId)` | Admin | Fines on one loan |
| `getFineHistory(fineId)` | Admin | Payments and refunds of a fine |
| `payFine(fineId, amount)` | Admin | Desk payment. No amount means everything still owed |
| `waiveFine(fineId, reason)` | Admin | Waiver. A reason is required |
| `refundFine(fineId, amount, reason)` | Admin | Give money back (section 6.9). No amount means everything |

"Internal" methods run inside the caller's transaction, so a failure rolls back the loan or payment change too.

### 6.2 Lifecycle

```
created by return or lost  ->  PENDING  ->  PAID    (desk or online, once nothing is owed)
                                  |
                                  +------>  WAIVED  (admin, or a lost book was found)
```

- Only a `PENDING` fine can be settled. Anything else returns 400.
- The fine row is locked (`findByIdForUpdate`) while settling.
- Settling sets `status`, `settledDate` and `settlementSource`, and `settledBy` when an admin did it.
- The amount never changes after creation. `paidAmount` grows with each payment.
- A fine can be paid in parts, at the desk, online or both. It stays `PENDING`, and keeps blocking the member, until `paidAmount` reaches `amount`.
- A refund never changes the status: a refunded fine is still `PAID` or `WAIVED`.

| Settled by | `status` | `settlementSource` |
|---|---|---|
| Admin `pay` | `PAID` | `ADMIN_DESK` |
| Admin `waive`, or a lost book found | `WAIVED` | `ADMIN_WAIVER` |
| Confirmed online payment | `PAID` | `ONLINE_PAYMENT` |

For a fine paid in parts, the source is that of the last part.

### 6.3 What "waived" means

The library cancels what is left of the fine and the member does not pay it. It is an admin action, for example for a late return caused by a hospital stay, a book that was already damaged at checkout, or a fine created by mistake.

| | `PAID` | `WAIVED` |
|---|---|---|
| Money collected | Yes | Only what was paid before the waiver, if anything |
| Fine still owed | No | No |
| Blocks borrowing | No, once all fines are cleared | No, once all fines are cleared |
| Set by | Admin at the desk, or online payment | Admin only |

The amount stays on the record, so reports can show collected versus waived money. The admin has to give a reason (`waiverReason`), kept with their name (`settledBy`). Both are for staff: the member's own responses leave them out. Money paid before the waiver can be refunded afterwards.

### 6.4 When fines are created

| Event | Fines recorded (in order) |
|---|---|
| Good return, on time | None |
| Good return, late | `OVERDUE` |
| Damaged return, on time | `DAMAGE` |
| Damaged return, late | `DAMAGE`, then `OVERDUE` |
| Lost, on time | `LOST` |
| Lost, late | `OVERDUE`, then `LOST` |
| Lost book found damaged | `DAMAGE` |

### 6.5 Admin settlement while a payment is in flight

An admin cannot pay or waive a fine, or mark its lost book as found, while its latest payment is `PENDING` or `PROCESSING`. The call returns 400 ("An online payment is in progress for this fine..."). Once that payment is cancelled, expired or failed, the admin can settle the fine again. This prevents a member paying online for a fine that was waived a moment earlier.

### 6.6 Summary

`FineSummaryResponse` has `totalPending` (what is still owed on `PENDING` fines, `0.00` when none), `pendingCount`, and `borrowingBlocked` (true when `pendingCount > 0`). The total and count are two separate reads inside one read-only transaction. A fine settled between them could make them briefly disagree, which is harmless for display. For payments the amount is always recomputed from locked rows.

### 6.7 N+1 safety

- List queries (`search`, `findByUser`, `findByBookLoan_Id`, `findWithDetailsById`) use `@EntityGraph(attributePaths = {"bookLoan", "bookLoan.book", "payment", "settledBy"})`. A page of 10 costs 2 queries (data and count).
- The two page queries have explicit `countQuery` so the count carries no joins.
- `findByIdForUpdate` deliberately has no graph, because it would lock the joined loan and book rows.
- The user is never joined. The mapper reads only `user.getId()`, which Hibernate takes from the foreign key without loading the row.
- The refund list and both history queries fetch `payment` the same way.

To verify, set `spring.jpa.properties.hibernate.generate_statistics=true` and `logging.level.org.hibernate.stat=DEBUG`, then call `GET /api/admin/fines?size=10`. You should see about 2 statements.

### 6.8 Sorting

Fines: `id`, `type`, `amount`, `status`, `settledDate`, `createdAt`. Refunds: `id`, `amount`, `status`, `createdAt`, `completedAt`. Anything else returns 400.

### 6.9 Refunds (`RefundService`)

An admin can give back any part of what was paid for a **settled** fine. For a fine that is still `PENDING`, waive it first.

- The newest payment is returned first, each up to what it paid off.
- Money paid at the desk is recorded as handed back: `DESK`, `COMPLETED` at once. Handing over the cash is up to the admin.
- Money paid online is queued: `GATEWAY`, `PENDING`. `RefundScheduler` sends it within about a minute.
- One refund of a fine paid in several ways makes one `payment_refunds` row for each payment it came from.

Refunds also start by themselves, when money arrives that cannot be used:

| Reason on the refund | When |
|---|---|
| "Fine was already settled" | An online payment came through for a fine that had meanwhile been paid or waived (section 8.4) |
| "Membership was already paid for" | A second payment came through for a subscription that is already active |
| "Membership could not be started" | A payment came through for a subscription that was cancelled, or while the member has another active one |
| "Book found" | A lost book was found with `refundReplacement = true` |

How the job sends a refund:

1. It is queued in the same transaction as the change that caused it, so it can never be forgotten.
2. The job claims it (`PROCESSING`) in one transaction, calls the gateway with no transaction open, and saves the outcome in another. A slow gateway never holds a database lock.
3. What the gateway answers decides what happens next:

| The gateway says | Refund becomes |
|---|---|
| Finished | `COMPLETED`, with the gateway's refund id |
| Accepted, but not finished | Stays `PROCESSING`, with the gateway's refund id |
| Refused, or the call failed | `FAILED`, with what the gateway answered |

4. Once an hour the job asks again about every refund that is `PROCESSING` with a gateway refund id, until it is `COMPLETED` or `FAILED`. If the gateway can't be reached, it stays as it is until the next hour.
5. One left `PROCESSING` for 10 minutes without a gateway refund id, for example by a restart, becomes `FAILED` too.

So `COMPLETED` means that the gateway has finished the refund, not only that it accepted it. A completed refund is not checked again.

Sending one twice is safe. Each refund carries its id to the gateway (Razorpay `receipt`, Stripe metadata), and the strategy looks for it there before sending. One the gateway has already failed is sent as a new one.

A `FAILED` refund waits for an admin, who has two ways to deal with it:

| Endpoint | When | What it does |
|---|---|---|
| `PATCH /api/admin/payments/refunds/{refundId}/retry` | The gateway should try again | Back to `PENDING`, and the job sends it |
| `PATCH /api/admin/payments/refunds/{refundId}/complete` | The money was given back outside the app, for example in the gateway's dashboard or in cash | `COMPLETED` with method `DESK`, failure reason cleared. It is never sent again |

Both need the refund to be `FAILED` (400 otherwise).

---

## 7. `PaymentService` changes

### 7.1 `createFinePaymentOrder(CreateFinePaymentRequest)`

Runs in one transaction:

1. Load the current user. 404 if missing, 403 if the account is disabled.
2. `fineService.lockPayableFines(...)` locks the fines and validates owner, status and in-flight payments.
3. Add up what the fines still owe, scaled to 2 decimals. If the request has an `amount`, check it (section 8.2) and use that instead.
4. Resolve the gateway strategy from `paymentGateway`.
5. `paymentMapper.toFinePaymentEntity(...)` builds a `PENDING` payment, saved with `paymentRepository.save`.
6. `fineService.attachPayment(fines, savedPayment)` sets `fine.payment` and adds a `fine_payments` row for each fine.
7. `strategy.createPayment(savedPayment)` creates the gateway link.
8. Returns `paymentMapper.toOrderResponse(savedPayment, link)`.

If step 7 throws, the transaction rolls back, so no orphan payment row or fine link remains.

### 7.2 `handlePaymentStatus` (shared by verify, Razorpay webhook, Stripe webhook)

1. Already `CONFIRMED`: return (idempotent). A different gateway payment id throws.
2. Not `PENDING` or `PROCESSING`: ignore the update, **unless it is `CONFIRMED`**. Money that arrives for a payment we had given up on (`CANCELLED`, `EXPIRED` or `FAILED`) is accepted, and either used or sent back.
3. For `CONFIRMED`: require gateway payment id, amount and currency. Reject mismatched amount (BigDecimal compare) or currency.
4. Store `gatewayPaymentId` and `completedPaymentAt`.
5. If the payment has a subscription: lock it, then activate it, or refund the whole payment if it cannot start. It cannot start when it is already active, was cancelled by the member, or the member has another active subscription. A subscription that is refused this way while still `PENDING` or `PROCESSING` becomes `CANCELLED`, so the member can subscribe again.
   5b. If `paymentType == FINE`: `fineService.settleFinesForPayment(payment)`. If it returns a left-over amount, that is refunded.
6. Set the payment status and failure reason. For non-confirmed outcomes, sync the subscription status when there is one, **unless that subscription is already active or confirmed**. An old payment that fails, expires or is cancelled can't take away a membership that another payment has started.

A refund never changes the payment's status: it stays `CONFIRMED`, with `refundedAmount` above 0.

### 7.3 Other changes

- `paymentVerify`, `handleRazorpayWebhook` and `handleStripeWebhook` are unchanged and reach fines through `handlePaymentStatus`. The verify response now also carries `refundedAmount`, so the member can be told when money is on its way back.
- `getAllPayments(Pageable)` now delegates to `getAllPayments(null, pageable)`.
- `getAllPayments(PaymentType, Pageable)` filters with `paymentRepository.findByPaymentType` when a type is given.
- `PaymentStrategy` can also send a refund, follow up on one, look up what became of a payment page, and close a page.
- `POST /api/payments/create/{subscriptionId}` answers 400 for a subscription that was cancelled, and while the member already has an active membership. The money could not be used, so it would only be sent straight back.

### 7.4 Stale payments

`PaymentScheduler` looks every minute for payments that were never finished:

| Status | Looked into after | Why |
|---|---|---|
| `PENDING` | 30 minutes | The member opened the payment page and left |
| `PROCESSING` | 24 hours | The member finished, but the bank never settled it |

Both are counted from when the payment was created, and both are settings (section 4).

The member may have paid without coming back to the site, and the webhook may have been lost. So the job asks the gateway first, with no transaction open:

| The gateway says the payment page is | What happens |
|---|---|
| Paid | The payment is confirmed, as if its webhook had arrived (section 7.2) |
| Open | The page is closed at the gateway, then the payment is cancelled |
| Closed, expired or unknown, or there never was one | The payment is cancelled |
| Complete but not paid yet (Stripe) | A `PENDING` payment becomes `PROCESSING`, a `PROCESSING` one is cancelled |
| No answer, or the page can't be closed | Nothing, the next run tries again |

A cancelled payment frees its fines and its subscription. Its failure reason is "Payment was not completed in time". The update checks the status again, so a payment confirmed at that moment is left alone. If money arrives for it after all, it is treated as a late confirmation (section 7.2).

Payments are handled one by one, 50 per run, so one that can't be dealt with yet doesn't hold up the others.

The same job cancels subscriptions that are still `PENDING` after 30 minutes with no payment in progress, for example when the member never got as far as the payment page. The member can then subscribe again.

### 7.5 `PaymentMapper.toFinePaymentEntity(gateway, user, amount, fines)`

Builds a payment with: user, no subscription, type `FINE`, the gateway, the amount, currency `INR`, a `TXN-<uuid>` transaction id (same scheme as `toEntity`), status `PENDING`, description "Library fine payment (N fine(s))", and `initiatedPaymentAt = now`. `toResponse` null-guards the subscription and now includes `refundedAmount`, as does `toVerificationResult`.

### 7.6 `PaymentRepository`

Added `findByPaymentType`, `findByIdForUpdate`, `findStale` and `cancelStalePayments` (section 11.2). All other methods are unchanged and work for fine payments.

---

## 8. Online fine payment

### 8.1 Flow

```
Member                     PaymentServiceImpl                 FineService
  | POST /api/fines/pay            |                                |
  |------------------------------->| lockPayableFines ------------->| lock rows, check owner,
  |                                |                                | PENDING, no payment in flight
  |                                | amount = what they owe         |
  |                                | save Payment (type FINE)       |
  |                                | attachPayment ---------------->| fine.payment = payment,
  |                                |                                | fine_payments rows
  |                                | strategy.createPayment         |
  |<-------------------------------| order + payment link           |
  | pays on Razorpay / Stripe      |                                |
  |                                |                                |
Gateway webhook or POST verify     |                                |
  |------------------------------->| handlePaymentStatus(CONFIRMED) |
  |                                | settleFinesForPayment -------->| paidAmount grows, and
  |                                |                                | PENDING -> PAID at 0 owed
  |                                |<-------------------------------| left-over amount
  |                                | refund what is left over       |
```

### 8.2 Rules

| Rule | Behaviour |
|---|---|
| Amount | What the fines still owe, worked out by the server |
| Part payment | With a **single** fine the member may send a smaller `amount`. At least Rs 1, at most what is owed, and it must leave either nothing or at least Rs 1, because the gateways take no less. Otherwise 400. An `amount` with several fines is 400 |
| Selection | Either `fineIds` or `payAllPending = true`, never both and never neither (400) |
| Duplicate ids | Removed before the lookup |
| Missing fine | 404 |
| Ownership | Another user's fine returns 403 |
| Status | Every fine must be `PENDING`, else 400 |
| Double payment | A fine whose latest payment is `PENDING` or `PROCESSING` is rejected with 400 |
| Pay all with none pending | 400 |
| Locking | Fines are locked ordered by id, so two concurrent requests cannot create two orders for the same fine |
| Success | Webhook or verify adds to `paidAmount`. Once nothing is owed the fine is `PAID` with `settledDate` and `settlementSource = ONLINE_PAYMENT`. After a part payment it stays `PENDING`, and the rest can be paid at once |
| Failure, cancel, expiry | Fines stay `PENDING` and can be paid again |
| Currency | INR |

### 8.3 Idempotency

- `handlePaymentStatus` returns early when the payment is already `CONFIRMED`, so a duplicate webhook or verify never reaches `settleFinesForPayment` a second time.
- `settleFinesForPayment` only takes what a fine still owes. Fines that owe nothing are logged and skipped.
- What the fines no longer need is refunded by itself. The payment is still confirmed, so the webhook does not loop on retries.
- The payment row is locked (`...ForUpdate`) before any status change.

### 8.4 Edge cases

| Case | Behaviour |
|---|---|
| Duplicate webhook or verify | No-op, returns the confirmed result |
| Payment cancelled, expired or failed | Fines stay `PENDING` |
| Abandoned `PENDING` payment | After 30 minutes the stale job closes its payment page and cancels it, which frees the fines |
| Member paid, but the webhook was lost and the member never came back | The stale job finds out from the gateway and confirms the payment |
| Gateway can't be reached when the stale job asks | The payment stays in flight, and is tried again every minute |
| Stripe payment stuck in `PROCESSING` | Stays in flight until its webhook arrives, or for 24 hours at most. Then the stale job asks Stripe, and confirms or cancels it |
| Admin waives a fine mid-payment | Blocked with 400 while the payment is in flight |
| Member has no pending fines | 400 |
| Fine amount changes between order and payment | Cannot happen, amounts are immutable |
| Gateway call fails while creating the order | The exception rolls back the payment row and the fine links |
| Payment confirmed after it was already cancelled, expired or failed | Accepted. It pays what the fine still owes, and anything left over is refunded |
| The same fine paid twice (an old payment page and the desk, or two pages) | The first payment settles the fine, all of the second is refunded |
| A pay-all payment, and one of its fines was settled meanwhile | The others are paid, that fine's share is refunded |
| Order created before the upgrade, paid after it | Has no `fine_payments` rows, so it counts in full for each fine linked to it |
| Retry after a failed attempt | Allowed. `Fine.payment` points to the new attempt |

---

## 9. REST endpoints

### 9.1 Member

| Method | Path | Success | Error codes | Purpose |
|---|---|---|---|---|
| POST | `/api/book-loans` | 201 | 400, 403, 404 | Check out |
| PATCH | `/api/book-loans/{loanId}/renew` | 200 | 400, 403, 404 | Renew |
| GET | `/api/book-loans/me?status=` | 200 | 400 | My loans |
| GET | `/api/fines/me?status=` | 200 | 400 | My fines |
| GET | `/api/fines/me/summary` | 200 | | Total owed, blocked flag |
| GET | `/api/fines/policy` | 200 | | Late fee, cap, renewal rules, payment time limit |
| GET | `/api/fines/{fineId}/history` | 200 | 403, 404 | Payments and refunds of one of my fines |
| POST | `/api/fines/pay` | 201 | 400, 403, 404 | Create an online payment for fines, or for part of one |
| POST | `/api/payments/verify` | 200 | 400, 404 | Verify the fine payment (existing, reused) |
| POST | `/api/payments/create/{subscriptionId}` | 201 | 400, 403, 404 | Pay for a membership (existing). Now also 400 for a cancelled subscription, and while another membership is active |

### 9.2 Admin

| Method | Path | Success | Error codes | Purpose |
|---|---|---|---|---|
| POST | `/api/admin/book-loans/users/{userId}` | 201 | 400, 403, 404 | Check out for a user |
| PATCH | `/api/admin/book-loans/{loanId}/return` | 200 | 400, 403, 404 | Return (good or damaged) |
| PATCH | `/api/admin/book-loans/{loanId}/lost` | 200 | 400, 403, 404 | Report lost |
| PATCH | `/api/admin/book-loans/{loanId}/found` | 200 | 400, 403, 404 | A lost book was found (good or damaged) |
| GET | `/api/admin/book-loans/{loanId}` | 200 | 403, 404 | Loan by id |
| GET | `/api/admin/book-loans/search` | 200 | 400, 403 | Search loans |
| GET | `/api/admin/book-loans/users/{userId}?status=` | 200 | 400, 403, 404 | A user's loans |
| GET | `/api/admin/book-loans/overdue` | 200 | 400, 403 | Overdue loans |
| GET | `/api/admin/fines?status=` | 200 | 400, 403 | All fines |
| GET | `/api/admin/fines/{fineId}` | 200 | 403, 404 | Fine by id |
| GET | `/api/admin/fines/users/{userId}?status=` | 200 | 400, 403, 404 | A user's fines |
| GET | `/api/admin/fines/users/{userId}/summary` | 200 | 403, 404 | A user's fine summary |
| GET | `/api/admin/fines/loans/{loanId}` | 200 | 403 | Fines of a loan |
| GET | `/api/admin/fines/{fineId}/history` | 200 | 403, 404 | Payments and refunds of a fine |
| PATCH | `/api/admin/fines/{fineId}/pay` | 200 | 400, 403, 404 | Desk payment, whole or part. Body optional |
| PATCH | `/api/admin/fines/{fineId}/waive` | 200 | 400, 403, 404 | Waive. **The body with a `reason` is now required** |
| POST | `/api/admin/fines/{fineId}/refund` | 200 | 400, 403, 404 | Give money back |
| GET | `/api/admin/payments?paymentType=` | 200 | 400, 403 | Payments, filterable to `FINE` or `MEMBERSHIP` |
| GET | `/api/admin/payments/refunds?status=` | 200 | 400, 403 | Refunds, optional status filter |
| PATCH | `/api/admin/payments/refunds/{refundId}/retry` | 200 | 400, 403, 404 | Send a failed refund again |
| PATCH | `/api/admin/payments/refunds/{refundId}/complete` | 200 | 400, 403, 404 | A failed refund was given back outside the app. No body |

Webhooks are unchanged: `/api/payments/webhook/razorpay` and `/api/payments/webhook/stripe`. No new public paths were added.

Route notes: literal paths (`/search`, `/overdue`, `/fines`, `/users/...`, `/loans/...`) never clash with `/{id}` paths because of segment count or literal priority.

### 9.3 Defaults

- Page size 10.
- Loans: sort `checkoutDate` descending (overdue list: `dueDate` ascending).
- Fines: sort `createdAt` descending.
- Payments and refunds: sort `id` descending. Fine history: newest first, not paged.
- All responses use `SuccessResponse<T>`: `new SuccessResponse<>(true, message, data, LocalDateTime.now(), statusCode)`.

### 9.4 Success messages

| Endpoint | Message |
|---|---|
| Checkout (member, admin) | "Book checked out successfully" |
| Renew | "Book loan renewed successfully" |
| Return | "Book checked in successfully" |
| Lost, found | "Book loan marked as lost", "Book marked as found" |
| Loan reads | "Book loan retrieved successfully", "Book loans retrieved successfully", "Book loans search completed successfully", "Overdue loans retrieved successfully" |
| Fine reads | "Fines retrieved successfully", "Fine retrieved successfully", "Fine summary retrieved successfully", "Fine history retrieved successfully", "Policy retrieved successfully" |
| Pay fines | "Fine payment order created successfully" |
| Desk pay | "Fine marked as paid", or "Part payment recorded" when some is still owed |
| Waive, refund | "Fine waived", "Refund recorded" |
| Payments, refunds | "Payments fetched successfully", "Refunds fetched successfully", "Refund queued" (retry), "Refund marked as done" (complete) |

---

## 10. DTOs

**`CreateBookLoanRequest`**: `bookId`, `requestedDurationDays` (5 to 50), `notes`. Existing. `type` is still accepted but ignored, and no longer required.

**`UpdateBookRequest`**: `totalCopies` may now be 0, so a book that has lost every copy can still be edited.

**`ReturnBookLoanRequest`** (body optional):

| Field | Rules |
|---|---|
| `notes` | Max 1000 characters |
| `condition` | `GOOD` or `DAMAGED`. Null means `GOOD` |
| `damageFine` | `@DecimalMin("0.01")`, `@Digits(8, 2)`. Required when `DAMAGED`, rejected when `GOOD` |

**`MarkLostRequest`**:

| Field | Rules |
|---|---|
| `replacementCharge` | `@NotNull`, `@DecimalMin("0.01")`, `@Digits(8, 2)` |
| `notes` | Max 1000 characters |

**`FoundBookRequest`** (body optional):

| Field | Rules |
|---|---|
| `condition` | `GOOD` or `DAMAGED`. Null means `GOOD` |
| `damageFine` | `@DecimalMin("0.01")`, `@Digits(8, 2)`. Required when `DAMAGED`, rejected when `GOOD` |
| `refundReplacement` | Optional boolean. True returns what was paid of the replacement charge. Null means false |
| `notes` | Max 1000 characters |

**`PayFineRequest`** (body optional): `amount`, `@DecimalMin("0.01")`, `@Digits(8, 2)`. Null pays everything still owed.

**`WaiveFineRequest`**: `reason`, `@NotBlank`, max 500 characters.

**`RefundFineRequest`**: `amount`, `@DecimalMin("0.01")`, `@Digits(8, 2)`, null returns everything. `reason`, `@NotBlank`, max 500 characters.

**`CreateFinePaymentRequest`**:

| Field | Rules |
|---|---|
| `paymentGateway` | `@NotNull` |
| `fineIds` | Optional list of fine ids |
| `payAllPending` | Optional boolean. Exactly one of `fineIds` and `payAllPending` must be used |
| `amount` | Optional, `@DecimalMin("1.00")`, `@Digits(8, 2)`. Pays part of a single fine (section 8.2) |

**`BookLoanResponse`**: gained `estimatedFine` (section 5.7).

**`FineResponse`**: `id`, `userId`, `bookLoanId`, `bookTitle`, `type`, `amount`, `status`, `reason`, `settledDate`, `settlementSource`, `paymentId`, `paymentStatus`, `paidAmount`, `outstandingAmount`, `refundedAmount`, `waiverReason`, `settledById`, `settledByName`, `createdAt`. `paymentId` and `paymentStatus` are those of the latest online payment. `waiverReason`, `settledById` and `settledByName` are always null on `/api/fines/me`.

**`FineHistoryResponse`**: `payments` (list of `FinePaymentResponse`) and `refunds` (list of `RefundResponse`).

**`FinePaymentResponse`**: `id`, `paymentId`, `source`, `paymentGateway`, `paymentStatus`, `amount`, `appliedAmount`, `refundedAmount`, `transactionId`, `createdAt`. Desk money has no payment, gateway or transaction id, and always shows `CONFIRMED`.

**`RefundResponse`**: `id`, `userId`, `paymentId`, `fineId`, `amount`, `currency`, `method`, `status`, `paymentGateway`, `reason`, `failureReason`, `gatewayRefundId`, `createdAt`, `completedAt`. `reason` and `failureReason` are null in the member's history.

**`FinePolicyResponse`**: `finePerDay`, `maxOverdueFine`, `renewalExtensionDays`, `maxRenewals`, `paymentMinutes`.

**`PaymentResponse`** and **`PaymentVerificationResult`**: gained `refundedAmount`.

**`FineSummaryResponse`**: `totalPending` (BigDecimal), `pendingCount` (long), `borrowingBlocked` (boolean).

Example summary response:

```json
{
  "success": true,
  "message": "Fine summary retrieved successfully",
  "data": { "totalPending": 125.00, "pendingCount": 2, "borrowingBlocked": true },
  "timestamp": "2026-12-11T10:30:00",
  "statusCode": 200
}
```

---

## 11. Repositories

### 11.1 `FineRepository`

| Method | Purpose |
|---|---|
| `existsByUser_IdAndStatus(userId, status)` | Pending check on every checkout and renewal |
| `existsByBookLoan_IdAndType(loanId, type)` | Duplicate fine guard |
| `countByUser_IdAndStatus(userId, status)` | Summary count |
| `findByIdForUpdate(id)` | Lock one fine (no graph) |
| `findWithDetailsById(id)` | Fine with loan, book, payment and settling admin (graph) |
| `findByLoanAndTypeForUpdate(loanId, type)` | Lock one fine of a loan, for a lost book that was found |
| `findAllByIdForUpdate(ids)` | Lock several fines, ordered by id |
| `findPendingByUserForUpdate(userId)` | Lock all pending fines of a user, ordered by id |
| `findByPaymentIdForUpdate(paymentId)` | Lock the fines of a payment, ordered by id |
| `findByBookLoan_Id(loanId)` | Fines of a loan (graph) |
| `search(status, pageable)` | Admin list (graph, count query) |
| `findByUser(userId, status, pageable)` | User list (graph, count query) |
| `sumPendingByUser(userId)` | Total still owed (`amount - paidAmount`), null when none |

`sumPendingByUser` uses a plain `sum(...)` instead of `coalesce(sum(...), 0)` because mixing a decimal sum with an integer literal can fail type checks in Hibernate 6. The service converts null to `0.00`.

Optional index for members with many fines: `CREATE INDEX idx_fine_user_created ON fines (user_id, created_at DESC);`

### 11.2 `PaymentRepository`

| Method | Purpose |
|---|---|
| `findByPaymentType(type, pageable)` | Admin list, one type |
| `findByIdForUpdate(id)` | Lock a payment before its `refundedAmount` changes |
| `findStale(afterId, pendingCutoff, processingCutoff, limit)` | Unfinished payments that are old enough to look into, oldest first |
| `cancelStalePayments(ids, from, to, reason)` | Cancel those that are still in the same status |

`SubscriptionRepository.syncCancelledSubscriptions(paymentIds, from, to)` follows it: the subscriptions of those payments take the same status. `SubscriptionRepository.cancelAbandoned(cutoff, now)` cancels the ones nobody is paying for.

### 11.3 `BookLoanRepository`

- `ACTIVE_STATUSES` must be exactly `CHECKED_OUT` and `OVERDUE`.
- `countOverDueBookLoanByUser` and `BookLoanSpecifications.overdue()` filter on status `CHECKED_OUT` or `OVERDUE` **and** `actualReturnDate IS NULL`, plus a due date before now. Otherwise a lost loan (no return date) counts as overdue forever.
- `markOverdue(now)` is the bulk update behind `LoanScheduler`.

### 11.4 `FinePaymentRepository`

| Method | Purpose |
|---|---|
| `findByPayment_IdOrderByFine_Id(paymentId)` | What a payment covers |
| `findByFine_IdOrderByIdDesc(fineId)` | A fine's payments, newest first (graph: payment) |

### 11.5 `PaymentRefundRepository`

| Method | Purpose |
|---|---|
| `search(status, pageable)` | Admin list (graph, count query) |
| `findByFine_IdOrderByIdDesc(fineId)` | A fine's refunds, newest first (graph: payment) |
| `findIdsByStatus(status, limit)` | The next refunds to send |
| `findSentIds(status, limit)` | Refunds the gateway accepted, to follow up on |
| `findByIdForUpdate(id)` | Lock one refund |
| `failInterrupted(...)` | `PROCESSING` for too long without a gateway refund id becomes `FAILED` |

---

## 12. Mappers

**`FineMapper`** (`@Component`): `toResponse(Fine)` and `toResponseList(List<Fine>)` for admins, `toMemberResponse(Fine)` without the waiver reason and the admin's name, and `toPaymentResponse(FinePayment)`. No `toEntity`, because fines are created only by the service. Lazy reads need a transaction, which the service methods provide.

**`RefundMapper`**: `toResponse(PaymentRefund)` for admins, `toMemberResponse(PaymentRefund)` without the reason and the gateway's error. A desk refund is always in INR.

**`BookLoanMapper`**: `toEntity` always starts a loan as `CHECKOUT`. `toResponse` adds `estimatedFine`.

**`PaymentMapper`**: `toFinePaymentEntity` added (section 7.5), `refundedAmount` in both responses.

---

## 13. Swagger and `OpenApiConfig`

- One OpenAPI document. Tags are assigned from URL prefixes in the `MODULES` list, so controllers carry no `@Tag` (`AdminPaymentController` still has one, which the module's tag replaces).
- `bearerAuth` is added automatically to every operation that is not in `PUBLIC_PATHS` or `PUBLIC_WEBHOOK_PATHS`, so controllers carry no `@SecurityRequirement`. Keeping both would list it twice.
- New modules:

| Group | Tag | Prefix |
|---|---|---|
| Member API | My Book Loans | `/api/book-loans` |
| Member API | My Fines | `/api/fines` |
| Admin API | Manage Book Loans | `/api/admin/book-loans` |
| Admin API | Manage Fines | `/api/admin/fines` |

- Matching is `path.equals(prefix) || path.startsWith(prefix + "/")`, so `/api/books` never matches `/api/book-loans`.
- Every operation documents its success and error codes with `@ApiResponses`. The rules for checkout, renewal, return, lost, found and online payment are written in the `@Operation` descriptions.

---

## 14. Security rules

```java
.authorizeHttpRequests(authorize -> authorize
        // login, sign up, OTP, plans, Swagger ...            permitAll
        .requestMatchers(HttpMethod.POST,
                "/api/payments/webhook/razorpay",
                "/api/payments/webhook/stripe").permitAll()   // gateway signature protects these
        .requestMatchers("/api/admin/**").hasRole("ADMIN")
        .requestMatchers("/api/**").authenticated()
        .anyRequest().permitAll()
)
```

Keep the admin rule above the general ones. No new public paths were added, because the existing verify endpoint and both webhooks are reused, and every new endpoint is under `/api/fines`, `/api/admin/fines`, `/api/admin/book-loans` or `/api/admin/payments`.

A member reads only their own fine history (403 otherwise), and never sees who waived a fine, why, or why a refund was made or failed.

---

## 15. Error catalogue

| HTTP | Message | Where |
|---|---|---|
| 400 | Loan duration must be between 5 and 50 days | Checkout |
| 400 | Book loan is not active. Current status: X | Return, lost |
| 400 | A damage charge greater than 0 is required for a damaged book | Return, found |
| 400 | Damage charge is only allowed when the book condition is DAMAGED | Return, found |
| 400 | A replacement charge greater than 0 is required for a lost book | Lost |
| 400 | Only a lost book can be marked as found. Current status: X | Found |
| 400 | Notes cannot exceed 1000 characters | Return, lost, found |
| 400 | Renewal would exceed the maximum loan duration of 50 days | Renew |
| 400 | Invalid sort field: x | All list methods |
| 400 | X fine already exists for loan N | Recording fines |
| 400 | Fine is not pending. Current status: X | Desk pay, waive |
| 400 | An online payment is in progress for this fine. Wait for it to finish or expire | Desk pay, waive, found |
| 400 | Only Rs X is still owed on this fine | Desk pay |
| 400 | Reason is required | Waive, refund (field error) |
| 400 | Only a settled fine can be refunded. Waive this one first | Refund |
| 400 | There is nothing to refund on this fine | Refund |
| 400 | Only Rs X can be refunded on this fine | Refund |
| 400 | Only a failed refund can be retried. Current status: X | Refund retry |
| 400 | Only a failed refund can be marked as done. Current status: X | Refund complete |
| 400 | This subscription was cancelled. Please subscribe again | Membership payment |
| 400 | You already have an active subscription | Membership payment |
| 400 | Provide either fineIds or payAllPending = true, not both and not neither | Online payment |
| 400 | You have no pending fines to pay | Online payment |
| 400 | Fine N is not pending. Current status: X | Online payment |
| 400 | A payment is already in progress for fine N | Online payment |
| 400 | Choose a single fine to pay only part of it | Online payment |
| 400 | Only Rs X is owed on this fine | Online payment |
| 400 | Leave at least Rs 1 to pay, or pay the whole fine | Online payment |
| 400 | Amount must be at least 1 | Online payment (field error) |
| 403 | Subscription is not active or has expired | Checkout |
| 403 | Overdue books must be returned before a new checkout | Checkout |
| 403 | Unpaid fines must be cleared before a new checkout | Checkout |
| 403 | Book is not active / Book is not available | Checkout |
| 403 | Book has already been checked out | Checkout |
| 403 | Book checkout limit for the subscription plan has been reached | Checkout |
| 403 | Your account is inactive. Please contact support. / User account is inactive | Checkout |
| 403 | You are not authorized to renew this loan | Renew |
| 403 | Your subscription is not active or has expired | Renew |
| 403 | Only active, non-overdue loans can be renewed | Renew |
| 403 | Unpaid fines must be cleared before renewing | Renew |
| 403 | Maximum number of renewals reached | Renew |
| 403 | You are not authorized to pay one or more of these fines | Online payment |
| 403 | User is not active. Please contact the support team. | Online payment |
| 403 | You are not authorized to view this fine | Fine history |
| 404 | No active subscription found for user id: N | Checkout, renew |
| 404 | Book not found with id: N | Checkout, return |
| 404 | Book Loan with id N not found | Loan reads, return, lost, found, renew |
| 404 | User not found with id: N / with username: x | Several |
| 404 | Fine with id N not found | Fine reads, history, settlement, refund |
| 404 | One or more fines were not found | Online payment |
| 404 | Refund with id N not found | Refund retry, refund complete |
| 409 | Database constraint violation. Please verify the submitted data. | Lost or damaged return of a book's last copy, when the migration of section 17 was not run |

Mapping: `ValidationException` is 400, `ForbiddenException` is 403, `NotFoundException` is 404, `IllegalStateException` is 409. `GlobalException` maps them.

---

## 16. Transactions and locking

- Class-level `@Transactional(readOnly = true)` on the loan and fine services, with `@Transactional` on every write. `PaymentServiceImpl` marks each method individually.
- Pessimistic write locks on the book, loan, fine, payment, subscription and refund rows before they change.
- Fines are recorded inside the loan transaction, so a loan change and its fines commit or roll back together.
- Lock order for fine payments: fines are always locked ordered by id. Creation locks fines first and then inserts a new payment row. Settlement locks the payment first, then its fines. Creation never waits on an existing payment lock (it only reads the old payment's status), so the two cannot deadlock.
- Refunding a fine locks the fine first and then the payments it was paid with, the other way round from settlement. They cannot deadlock: a refund only touches payments that are already confirmed, and confirming such a payment again returns before it locks any fine.
- The jobs call the gateways with no transaction open, both for refunds (section 6.9) and for stale payments (section 7.4).
- `availableCopies` changes on checkout (decrement), and on a good return or a lost book found in good condition (increment).
- `totalCopies` changes when a copy is damaged or lost (decrement), and when a lost book is found in good condition (increment, if that loan took it off). Both are under the book's lock.
- The overdue and stale payment jobs use bulk updates that check the status again, so they never overwrite a change made at the same moment.

---

## 17. Database changes

### 17.1 Closing the gaps: `docs/sql/loan-fine-gaps.sql`

Run it once per database. It is PostgreSQL, and safe to run again.

| Part | When | What |
|---|---|---|
| 1 | Always | Let `books.total_copies` be 0. Hibernate never changes a `CHECK` that already exists, so this is needed **even with `ddl-auto=update`**. Without it, reporting a book's last copy as lost or damaged fails with 409 |
| 2 | Unless `ddl-auto=update` does it | New columns `books_loan.copy_written_off`, `payments.refunded_amount`, `fines.paid_amount`, `refunded_amount`, `waiver_reason`, `settled_by`. New tables `fine_payments` and `payment_refunds` |
| 3 | Optional, commented out | Payment history for fines settled before this. Nothing depends on it |

With `ddl-auto=update` it can run before or after the first start. With any other setting, run it before starting the new version. Checked on PostgreSQL 15 both ways, on a database made by the previous version, with `ddl-auto=validate` accepting the result.

No data has to be migrated. A fine marked `PAID` before has `paidAmount` 0, and `getCollected()` takes its amount instead.

### 17.2 The first version of the module

For a database from before the fines module existed at all:

| Part | When | What |
|---|---|---|
| A | Fresh install | `CREATE TABLE fines` with all columns, constraints and indexes |
| B | Fines table already exists | Add `payment_id` and `settlement_source`, FK, index, and backfill settled rows (`WAIVED` becomes `ADMIN_WAIVER`, `PAID` becomes `ADMIN_DESK`) |
| C | Always | `payments.subscription_id` nullable. Add `FINE` to any `payment_type` check. Optional check that membership payments keep a subscription |
| D | Only if the earlier migration put fine columns on `books_loan` | Drop `overdue_fine`, `damage_fine`, `lost_fine`, `fine_status`, `fine_settled_date` and their indexes |

The backfill matters. Without it, existing `PAID` or `WAIVED` fines have no source, and `isSettlementValid()` would reject any later update to them.

That script (`sql/V1__fines_and_fine_payments.sql`) is not in this repository.

---

## 18. Changes needed in files not shared

All of these are done:

1. **`PaymentType`**: has `FINE`.
2. **`Payment` entity**: `subscription` is nullable.
3. **Razorpay and Stripe strategies**: neither reads the subscription, so fine payments are safe.
4. **Admin payments controller**: has the `paymentType` parameter.
5. **`BookLoanRepository` and `BookLoanSpecifications`**: the status and return-date conditions in section 11.3.
6. **Any `join p.subscription` query**: none. `syncCancelledSubscriptions` starts from the subscription, so it only ever concerns membership payments.
7. **`BookLoanResponse` and `BookLoanMapper`**: no stored fine fields. `estimatedFine` is worked out when it is read.

---

## 19. Assumptions

All checked against the code:

- `PaymentMapper.toEntity` sets user, subscription, type, gateway, amount, currency, a `TXN-<uuid>` id, `PENDING` status, description and `initiatedPaymentAt`. The fine version follows the same pattern.
- `PaymentResponse` includes `paymentType` and a nullable subscription id.
- `PaymentRepository` has the lock queries used by verify and the webhooks.
- `BaseEntity.getCreatedAt()` returns `Instant`.
- `SuccessResponse` constructor order is `(success, message, data, timestamp, statusCode)`.
- `AuthService.getCurrentUser()` returns an object with `id()`.

Still assumptions:

1. Currency is INR. Both strategies convert to paise by multiplying by 100.
2. The gateways take no less than Rs 1.
3. One instance of the application runs the jobs. Several would be safe, because every job checks the status under a lock or inside its update, but they would do the same work at the same time.

---

## 20. Test checklist

**Loans**
- Checkout succeeds, `availableCopies` drops by 1.
- Checkout rejected for each rule in section 5.2, with the right status code.
- Two simultaneous checkouts of the last copy: one succeeds, one gets "Book is not available".
- Renew adds 7 days and 1 renewal. Third renewal and renewal past 50 days are rejected.
- Good return on time: restocked, no fine.
- Good return late: restocked, one `OVERDUE` fine of the correct amount, capped at Rs 500.
- Good return with `damageFine`: 400, nothing changed.
- Damaged return: no restock, `totalCopies` drops by 1, `DAMAGE` fine, plus `OVERDUE` if late.
- Lost: no restock, `totalCopies` drops by 1, `LOST` fine, plus `OVERDUE` if late, `actualReturnDate` null.
- Last copy lost: `totalCopies` and `availableCopies` are both 0, no database error.
- Found in good condition: both counts back up, status `RETURNED`, what is owed of the `LOST` fine waived, `OVERDUE` fine kept.
- Found damaged: counts unchanged, status `DAMAGED`, `DAMAGE` fine.
- Found with `refundReplacement`: what was paid is refunded. Without it, kept.
- Found on a loan that is not `LOST`, or while its fine is being paid online: 400, nothing changed.
- Loan type: `CHECKOUT`, then `RENEWAL`, then `RETURN`.
- Past the due date: listed under `OVERDUE` and not under `CHECKED_OUT`, before and after the job runs. `estimatedFine` equals the fine recorded on return.
- Second return or lost on the same loan: 400.
- A `LOST` loan does not count as overdue and does not block the member by itself.

**Fines**
- Member with a `PENDING` fine cannot check out or renew (403). After pay or waive, they can.
- Desk pay sets `PAID`, `ADMIN_DESK`, `settledDate`. Waive sets `WAIVED`, `ADMIN_WAIVER`. Both set `settledBy`.
- Desk pay of a part: still `PENDING` and still blocking, summary shows the rest. Paying the rest settles it. More than is owed: 400.
- Waive without a reason: 400. The member's own list shows neither the reason nor the admin.
- Refund of a `PENDING` fine, of more than was paid, or of nothing: 400.
- Refund of a fine paid both ways: newest payment first, desk part `COMPLETED` at once, online part `PENDING` until the job runs.
- Refund the gateway accepts but hasn't finished: `PROCESSING` with a `gatewayRefundId`, not failed after 10 minutes, `COMPLETED` or `FAILED` once the hourly job hears so.
- Failed refund: `FAILED` with the gateway's answer, sent again only after a retry.
- Failed refund marked as done: `COMPLETED`, method `DESK`, no failure reason, never sent. Any other status: 400.
- Two admins paying or refunding the same fine at once: never more than was owed or paid.
- History: every attempt and refund, newest first. Someone else's: 403.
- Settling a non-pending fine: 400.
- Summary shows the right total, count and `borrowingBlocked`.
- A page of 10 fines runs about 2 SQL statements.

**Online payment**
- `fineIds` and `payAllPending` both set, or neither: 400.
- Someone else's fine: 403. Unknown id: 404. Already paid fine: 400.
- Order amount equals what the fines owe. With one fine a smaller `amount` is accepted, with several it is 400. More than is owed, or leaving less than Rs 1: 400.
- Second order while the first is `PENDING`: 400.
- Webhook then verify (and the reverse, and a duplicate webhook): fines settle once.
- Cancel or expire: fines stay `PENDING`, new order allowed.
- Admin pay or waive during an in-flight payment: 400.
- Stale job looks into a 30 minute old `PENDING` and a 24 hour old `PROCESSING` fine payment. Younger ones are left alone.
- Stale and unpaid: an open page is closed, the payment is cancelled, and the fine can be paid again.
- Stale but paid at the gateway: the payment is confirmed and the fine is paid.
- Stale, and the gateway can't be reached or won't close the page: nothing changes, tried again on the next run.
- Stripe session complete but unpaid: `PENDING` becomes `PROCESSING`.
- Cancelled payment confirmed late, fine still owed: the fine is paid. Already paid or waived: the money is refunded.
- Membership payment confirmed late: the membership starts. If the member has another one by then: refunded, and the active one is untouched.
- Two payment pages for one subscription, the first paid, the second cancelled or expired: the membership stays active.
- Paying for a cancelled subscription, or while another membership is active: 400.
- Subscription `PENDING` for 30 minutes with no payment in progress: cancelled, and the member can subscribe again.
- Admin payments list with `paymentType=FINE` shows only fine payments.

**Jobs and settings**
- All five jobs are registered on startup. With `app.scheduling.enabled=false`, none.
- Changing `app.library.fines.per-day` changes new fines, estimates and `GET /api/fines/policy`.

Unit tests for these rules are in `src/test/java/com/nikkssy/library_management`, under `services` and `crons`. They need no database.

---

## 21. Known gaps

### 21.1 Closed

| # | Gap | How it was closed |
|---|---|---|
| 1 | Damaged and lost copies stayed in stock | They come off `totalCopies`, which may reach 0 (section 5.3) |
| 2 | `OVERDUE` was never written | `LoanScheduler` stores it, and the filters go by the due date (section 5.7) |
| 3 | `BookLoanType` was never updated | Renew sets `RENEWAL`, return and found set `RETURN` |
| 4 | No running overdue fine | `estimatedFine` in the loan response (section 5.7) |
| 5 | A lost book could not be found again | `PATCH /api/admin/book-loans/{loanId}/found` (section 5.5) |
| 6 | No waiver audit | `waiverReason`, now required, and `settledBy` (section 6.3) |
| 7 | Stripe `PROCESSING` payments were never released | The stale job settles them after 24 hours (section 7.4) |
| 8 | Late confirmations were ignored | They are used for what is owed, and the rest is refunded (section 7.2) |
| 9 | No refunds or part payments | Both, at the desk and online (sections 6.9 and 8.2) |
| 10 | Fine policy was in constants | `app.library.*` settings (section 4) |
| 11 | Only the latest payment attempt was kept | `fine_payments` and the history endpoints (section 3.5) |
| 12 | A refund counted as done once the gateway accepted it | It stays `PROCESSING` until the gateway has finished it (section 6.9) |
| 13 | A failed refund could only be retried | It can also be marked as done (section 6.9) |
| 14 | A payment whose webhook was lost was cancelled, though the member had paid | The stale job asks the gateway first (section 7.4) |
| 15 | A cancelled payment's page could stay open | The payment is only cancelled once its page is closed (section 7.4) |
| 16 | A membership nobody paid for kept the member from subscribing | The stale job releases it (section 7.4) |
| 17 | An old payment could undo a membership that had already started | It no longer touches one that is active or confirmed (section 7.2) |

Found on the way and fixed too: no scheduled job ever ran (section 2), lost loans could count as overdue forever, and the admin payments list had no `paymentType` filter.

### 21.2 Remaining

1. **Refunds and payment checks have not been tried on a real gateway.** The Razorpay and Stripe calls for refunds and payment pages are written to their documentation and tested only with a stand-in. Try a small payment, an abandoned one and a refund in each test mode before relying on them.
2. **A refund is not instant.** The job sends it within about a minute, and the gateway can take days to finish it.
3. **A `FAILED` refund waits for an admin.** It is listed, but nobody is alerted and it is not retried by itself.
4. **Loan search ignores some of its own filters.** `BookLoanSearchSpecification` accepts date ranges and a search text, but `BookLoanSpecifications.from` does not apply them.

# BookLoan, Fine and Fine Payment: Complete Details

Package root: `com.nikkssy.library_management`
Stack: Spring Boot 3 (jakarta.*), Spring Data JPA, Spring Security (JWT), springdoc OpenAPI, Lombok. Mappers are hand-written `@Component` classes (no MapStruct). Currency is INR.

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

Status: **New** (did not exist), **Changed** (existing file updated), **Same** (reproduced as is), **Not shared** (edit required, see section 18).

| File | Status | Purpose |
|---|---|---|
| `entity/BookLoan.java` | Changed | `isOverdue()` now checks status. No fine fields |
| `entity/Fine.java` | New | Fine entity with payment link and settlement source |
| `entity/enums/BookLoanStatus.java` | Same | `CHECKED_OUT`, `RETURNED`, `OVERDUE`, `LOST`, `DAMAGED` |
| `entity/enums/BookLoanType.java` | Same | `CHECKOUT`, `RENEWAL`, `RETURN` |
| `entity/enums/BookCondition.java` | New | `GOOD`, `DAMAGED` |
| `entity/enums/FineType.java` | New | `OVERDUE`, `DAMAGE`, `LOST` |
| `entity/enums/FineStatus.java` | New | `PENDING`, `PAID`, `WAIVED` |
| `entity/enums/FineSettlementSource.java` | New | `ADMIN_DESK`, `ONLINE_PAYMENT`, `ADMIN_WAIVER` |
| `entity/enums/PaymentType.java` | Not shared | Add `FINE` |
| `entity/Payment.java` | Not shared | `subscription` must be nullable |
| `repository/FineRepository.java` | New | Fine queries, locks, entity graphs |
| `repository/PaymentRepository.java` | Changed | Added `findByPaymentType` |
| `repository/BookLoanRepository.java` | Not shared | `ACTIVE_STATUSES`, overdue count conditions |
| `repository/specification/BookLoanSpecifications.java` | Not shared | `overdue()` conditions |
| `dto/bookLoan/request/ReturnBookLoanRequest.java` | Changed | `condition`, `damageFine` |
| `dto/bookLoan/request/MarkLostRequest.java` | New | Lost report |
| `dto/fine/request/CreateFinePaymentRequest.java` | New | Pay fines online |
| `dto/fine/response/FineResponse.java` | New | Fine output |
| `dto/fine/response/FineSummaryResponse.java` | New | Pending total and count |
| `mapper/FineMapper.java` | New | Fine to response |
| `mapper/PaymentMapper.java` | Changed | Added `toFinePaymentEntity` |
| `services/impl/BookLoanService.java` | Changed | Added `markAsLost`, new `checkInBook` signature |
| `services/impl/FineService.java` | New | Fine service interface |
| `services/impl/PaymentService.java` | Changed | Added `createFinePaymentOrder`, `getAllPayments(type, pageable)` |
| `services/businessLogic/BookLoanServiceImpl.java` | Changed | Fines, damaged return, lost, validation |
| `services/businessLogic/FineServiceImpl.java` | New | Fine logic |
| `services/businessLogic/payment/PaymentServiceImpl.java` | Changed | Fine payments |
| `controllers/BookLoanController/BookLoanController.java` | Changed | Rules in Swagger, `@Tag` removed |
| `controllers/BookLoanController/AdminBookLoanController.java` | Changed | `/lost`, condition docs, `@Tag` removed |
| `controllers/FineController/FineController.java` | New | Member fines and payment |
| `controllers/AdminFineController/AdminFineController.java` | New | Admin fines |
| `config/OpenApiConfig.java` | Changed | Four new modules |
| `sql/V1__fines_and_fine_payments.sql` | New | Migration |
| Admin payments controller | Not shared | Add `paymentType` filter |
| Razorpay and Stripe strategies | Not shared | Null-safe subscription |

---

## 2. Overview and dependencies

| Service | Responsibility |
|---|---|
| `BookLoanService` (`BookLoanServiceImpl`) | Checkout, renewal, return (good or damaged), lost reporting, loan queries |
| `FineService` (`FineServiceImpl`) | Recording fines, settling them (desk, waiver or online), fine queries, summaries, payment support |
| `PaymentService` (`PaymentServiceImpl`) | Existing gateway flow (Razorpay, Stripe). Now also creates payments for fines and settles them |

**Dependency direction (one way only):**

```
BookLoanServiceImpl ──► FineService
PaymentServiceImpl  ──► FineService
FineController      ──► FineService, PaymentService
```

`FineServiceImpl` must never inject `BookLoanService` or `PaymentService`. It uses only the `Payment` entity and the `PaymentStatus` enum.

**Core business rule:** a member with any `PENDING` fine cannot check out or renew. The fine must be paid (desk or online) or waived first.

---

## 3. Data model

### 3.1 `BookLoan` (table `books_loan`)

| Field | Type | Notes |
|---|---|---|
| `id` | Long | Identity |
| `user` | `Users` | Lazy, required, FK `fk_bookloan_user` |
| `book` | `Book` | Lazy, required, FK `fk_bookloan_book` |
| `type` | `BookLoanType` | Required. Not updated on renew or return today |
| `status` | `BookLoanStatus` | Required |
| `checkoutDate` | Instant | `@PastOrPresent` |
| `loanDurationDays` | Integer | `@Min(5) @Max(50)`, plus DB `CHECK` |
| `dueDate` | Instant | Must equal `checkoutDate + loanDurationDays` |
| `actualReturnDate` | Instant | Set on return. **Not** set for lost books |
| `renewalCount` | Integer | `>= 0`, default 0 |
| `maxRenewalCount` | Integer | `>= 0`, default 0 |
| `notes` | String(1000) | Appended to, never overwritten |

Indexes: `user_id`, `book_id`, `status`, `due_date`, `(user_id, status)`.
DB check: `loan_duration_days BETWEEN 5 AND 50 AND renewal_count >= 0 AND max_renewal_count >= 0 AND renewal_count <= max_renewal_count`.

Bean Validation rules (`@AssertTrue`): due date after checkout date, return date not before checkout date, renewal count not above max, due date equals checkout plus duration.

Derived (not stored):

- `isOverdue()`: true only when status is `CHECKED_OUT` or `OVERDUE`, there is no return date, and now is after `dueDate`. `RETURNED`, `LOST` and `DAMAGED` loans are never overdue.
- `getOverdueDays()`: whole days past the due date, or 0 when not overdue.

### 3.2 `Fine` (table `fines`)

| Field | Type | Notes |
|---|---|---|
| `id` | Long | Identity |
| `user` | `Users` | Lazy, required, FK `fk_fine_user` |
| `bookLoan` | `BookLoan` | Lazy, required, FK `fk_fine_book_loan` |
| `type` | `FineType` | Required, length 20 |
| `amount` | BigDecimal(10,2) | `@Positive`, DB `CHECK (amount > 0)`. Never changes after creation |
| `status` | `FineStatus` | Required, default `PENDING` |
| `reason` | String(500) | Optional |
| `settledDate` | Instant | Set when paid or waived |
| `settlementSource` | `FineSettlementSource` | `ADMIN_DESK`, `ONLINE_PAYMENT`, `ADMIN_WAIVER`. Null while pending |
| `payment` | `Payment` | Lazy, nullable, FK `fk_fine_payment`. Latest online payment attempt |

Constraints and indexes:

- Unique `uk_fine_loan_type (book_loan_id, type)`: at most one fine of each type per loan. A double click or retry cannot create a duplicate.
- Indexes: `(user_id, status)`, `status`, `book_loan_id`, `payment_id`.
- "No fine" is the absence of a row. There is no `NONE` status.
- `isSettlementValid()` (`@AssertTrue`): a `PENDING` fine has no `settledDate` and no `settlementSource`. A `PAID` or `WAIVED` fine has both.

### 3.3 Fine to Payment link

`Fine.payment` points to the **latest** payment attempt. One payment can cover many fines (a "pay all" payment), so many fines point to one payment.

- `Payment.paymentType = FINE` marks fine payments. Subscription payments stay `MEMBERSHIP`.
- `Payment.subscription` is null for fine payments.
- `Payment.amount` always equals the sum of the linked fines, computed on the server.
- If a payment is cancelled, expires or fails, the fines stay `PENDING`. A retry overwrites `Fine.payment` with the new attempt. The old `Payment` row keeps its own history.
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

---

## 4. Policy constants

| Constant | Value | Where |
|---|---|---|
| `MAX_RENEWALS` | 2 | `BookLoanServiceImpl` |
| `RENEWAL_EXTENSION_DAYS` | 7 | `BookLoanServiceImpl` |
| `MIN_LOAN_DAYS` / `MAX_LOAN_DAYS` | 5 / 50 | `BookLoanServiceImpl` |
| `MAX_NOTES_LENGTH` | 1000 | `BookLoanServiceImpl` |
| `FINE_PER_DAY` | Rs 5.00 | `FineServiceImpl` |
| `MAX_OVERDUE_FINE` | Rs 500.00 | `FineServiceImpl` |
| `SECONDS_PER_DAY` | 86 400 | `FineServiceImpl` |
| Stale payment timeout | 30 minutes | `PaymentServiceImpl.cancelStalePayments` |
| Fine currency | `INR` | `PaymentMapper` |

**Overdue fine formula:** `lateDays = ceil(secondsLate / 86400)`, then `min(5.00 x lateDays, 500.00)`, scaled to 2 decimals. Any part of a day counts as a full day. Zero when on time. If the cap applies, the fine reason ends with "(fine capped)". The reason always shows the real number of late days, not the capped amount divided by the rate.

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
| `renewCheckOut(loanId)` | Member | Extend the due date by 7 days |
| `getLoanById(loanId)` | Admin | Single loan |
| `getMyBookLoans(status, pageable)` | Member | Own loans, optional status filter |
| `getBookLoans(searchSpecification, pageable)` | Admin | Search all loans |
| `getUserBookLoans(userId, status, pageable)` | Admin | Loans of one user. 404 if the user does not exist |
| `getOverdueLoans(pageable)` | Admin | Loans past due and not returned |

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

On success the loan is created as `CHECKED_OUT` with `maxRenewalCount = 2`, `dueDate = now + requested days`, and `availableCopies` drops by 1.

The cheap checks run before the book lock, so a rejected request never holds the lock. The lock stops two users from taking the last copy at the same time.

### 5.3 Return (`checkInBook`)

The loan row is locked. The loan must be `CHECKED_OUT` or `OVERDUE`, otherwise 400.

| Condition | Result |
|---|---|
| `GOOD` or omitted (also when the whole body is omitted) | Status `RETURNED`, copy restocked (`availableCopies + 1`). A `damageFine` in the request is rejected with 400 before anything changes |
| `DAMAGED` | `damageFine` above 0 required (400 otherwise). Status `DAMAGED`, copy **not** restocked, `DAMAGE` fine recorded |

In both cases, in this order:

1. `actualReturnDate` is set to now.
2. An `OVERDUE` fine is recorded if the book is late.
3. Request notes are appended to the loan notes as `[Return] ...`.

For a damaged return the fine reason is the trimmed request notes, or "Book returned damaged" when no notes are given.

### 5.4 Lost (`markAsLost`)

The loan must be `CHECKED_OUT` or `OVERDUE`, otherwise 400. `replacementCharge` above 0 is required.

1. Record the `OVERDUE` fine up to now (accrual stops at the moment it is reported lost).
2. Record the `LOST` fine with the replacement charge. Reason is the trimmed notes, or "Book reported lost".
3. Set status `LOST`. The copy is **not** restocked. `actualReturnDate` stays null.
4. Append notes as `[Lost] ...`.

### 5.5 Renewal (`renewCheckOut`)

| # | Check | Failure |
|---|---|---|
| 1 | Loan belongs to the current user | 403 |
| 2 | Active subscription exists | 404 |
| 3 | Subscription valid | 403 |
| 4 | Status `CHECKED_OUT` and not overdue | 403 |
| 5 | No `PENDING` fines | 403 |
| 6 | `renewalCount < maxRenewalCount` | 403 |
| 7 | New duration (`current + 7`) at most 50 days | 400 |

On success: `loanDurationDays += 7`, `dueDate = checkoutDate + newDuration` (keeps the entity rule consistent), `renewalCount += 1`.

### 5.6 Notes handling

`appendNotes` adds `[Label] text` on a new line after any existing notes. If the merged text would exceed 1000 characters the call fails with 400 and nothing is saved.

### 5.7 Sorting

Allowed: `id`, `checkoutDate`, `dueDate`, `actualReturnDate`, `status`, `loanDurationDays`, `renewalCount`. Anything else returns 400 on all four list methods.

---

## 6. `FineService`

### 6.1 Methods

| Method | Who | Purpose |
|---|---|---|
| `recordFine(loan, type, amount, reason)` | Internal | Create a `PENDING` fine. Ignores null or non-positive amounts. 400 if that type already exists on the loan |
| `recordOverdueFine(loan, until)` | Internal | Compute the late fine and record it if above 0 |
| `hasPendingFines(userId)` | Internal | Used by checkout and renewal |
| `getPendingTotal(userId)` | Internal | Sum of pending fines, `0.00` when none |
| `lockPayableFines(userId, fineIds, payAllPending)` | Internal (payments) | Lock and validate fines for an online payment |
| `attachPayment(fines, payment)` | Internal (payments) | Link the fines to the new payment |
| `settleFinesForPayment(payment)` | Internal (payments) | Mark linked fines `PAID` after a confirmed payment |
| `getMyFines(status, pageable)` | Member | Own fines |
| `getMyFineSummary()` | Member | Total, count, blocked flag |
| `getFineById(fineId)` | Admin | Single fine |
| `getFines(status, pageable)` | Admin | All fines, optional status |
| `getUserFines(userId, status, pageable)` | Admin | Fines of one user. 404 if the user does not exist |
| `getUserFineSummary(userId)` | Admin | Summary of one user. 404 if the user does not exist |
| `getLoanFines(loanId)` | Admin | Fines on one loan |
| `payFine(fineId)` | Admin | Desk payment |
| `waiveFine(fineId)` | Admin | Waiver |

"Internal" methods run inside the caller's transaction, so a failure rolls back the loan or payment change too.

### 6.2 Lifecycle

```
created by return or lost  ->  PENDING  ->  PAID    (desk or online)
                                  |
                                  +------>  WAIVED  (admin only)
```

- Only a `PENDING` fine can be settled. Anything else returns 400.
- The fine row is locked (`findByIdForUpdate`) while settling.
- Settling sets `status`, `settledDate` and `settlementSource`.
- The amount never changes after creation.

| Settled by | `status` | `settlementSource` |
|---|---|---|
| Admin `pay` | `PAID` | `ADMIN_DESK` |
| Admin `waive` | `WAIVED` | `ADMIN_WAIVER` |
| Confirmed online payment | `PAID` | `ONLINE_PAYMENT` |

### 6.3 What "waived" means

The library cancels the fine and the member does not pay it. It is an admin action, for example for a late return caused by a hospital stay, a book that was already damaged at checkout, or a fine created by mistake.

| | `PAID` | `WAIVED` |
|---|---|---|
| Money collected | Yes | No |
| Fine still owed | No | No |
| Blocks borrowing | No, once all fines are cleared | No, once all fines are cleared |
| Set by | Admin at the desk, or online payment | Admin only |

The amount stays on the record, so reports can show collected versus waived money.

### 6.4 When fines are created

| Event | Fines recorded (in order) |
|---|---|
| Good return, on time | None |
| Good return, late | `OVERDUE` |
| Damaged return, on time | `DAMAGE` |
| Damaged return, late | `DAMAGE`, then `OVERDUE` |
| Lost, on time | `LOST` |
| Lost, late | `OVERDUE`, then `LOST` |

### 6.5 Admin settlement while a payment is in flight

An admin cannot pay or waive a fine whose latest payment is `PENDING` or `PROCESSING`. The call returns 400 ("An online payment is in progress for this fine..."). Once that payment is cancelled, expired or failed, the admin can settle the fine again. This prevents a member paying online for a fine that was waived a moment earlier.

### 6.6 Summary

`FineSummaryResponse` has `totalPending` (sum of `PENDING` fines, `0.00` when none), `pendingCount`, and `borrowingBlocked` (true when `pendingCount > 0`). The total and count are two separate reads inside one read-only transaction. A fine settled between them could make them briefly disagree, which is harmless for display. For payments the amount is always recomputed from locked rows.

### 6.7 N+1 safety

- List queries (`search`, `findByUser`, `findByBookLoan_Id`, `findWithDetailsById`) use `@EntityGraph(attributePaths = {"bookLoan", "bookLoan.book"})`. A page of 10 costs 2 queries (data and count), down from up to 21.
- The two page queries have explicit `countQuery` so the count carries no joins.
- `findByIdForUpdate` deliberately has no graph, because it would lock the joined loan and book rows.
- The user is never joined. The mapper reads only `user.getId()` and `payment.getId()`, which Hibernate takes from the foreign keys without loading the rows.

To verify, set `spring.jpa.properties.hibernate.generate_statistics=true` and `logging.level.org.hibernate.stat=DEBUG`, then call `GET /api/admin/fines?size=10`. You should see about 2 statements.

### 6.8 Sorting

Allowed: `id`, `type`, `amount`, `status`, `settledDate`, `createdAt`. Remove `createdAt` if your `BaseEntity` names it differently.

---

## 7. `PaymentService` changes

### 7.1 `createFinePaymentOrder(CreateFinePaymentRequest)`

Runs in one transaction:

1. Load the current user. 404 if missing, 403 if the account is disabled.
2. `fineService.lockPayableFines(...)` locks the fines and validates owner, status and in-flight payments.
3. Sum the fine amounts, scaled to 2 decimals.
4. Resolve the gateway strategy from `paymentGateway`.
5. `paymentMapper.toFinePaymentEntity(...)` builds a `PENDING` payment, saved with `paymentRepository.save`.
6. `fineService.attachPayment(fines, savedPayment)` sets `fine.payment`.
7. `strategy.createPayment(savedPayment)` creates the gateway link.
8. Returns `paymentMapper.toOrderResponse(savedPayment, link)`.

If step 7 throws, the transaction rolls back, so no orphan payment row or fine link remains.

### 7.2 `handlePaymentStatus` (shared by verify, Razorpay webhook, Stripe webhook)

1. Already `CONFIRMED`: return (idempotent). A different gateway payment id throws.
2. Not `PENDING` or `PROCESSING`: ignore the update.
3. For `CONFIRMED`: require gateway payment id, amount and currency. Reject mismatched amount (BigDecimal compare) or currency.
4. Store `gatewayPaymentId` and `completedPaymentAt`.
5. If the payment has a subscription: set its payment status and activate it.
   5b. **New:** if `paymentType == FINE`: `fineService.settleFinesForPayment(payment)`.
6. Set the payment status and failure reason. For non-confirmed outcomes, sync the subscription status when there is one.

Nothing else in the method changed. It already null-checks the subscription.

### 7.3 Other changes

- `paymentVerify`, `handleRazorpayWebhook` and `handleStripeWebhook` are unchanged and reach fines through `handlePaymentStatus`.
- `getAllPayments(Pageable)` now delegates to `getAllPayments(null, pageable)`.
- `getAllPayments(PaymentType, Pageable)` filters with `paymentRepository.findByPaymentType` when a type is given.
- `cancelStalePayments` is unchanged. It cancels `PENDING` payments older than 30 minutes, which also frees abandoned fine payments.

### 7.4 `PaymentMapper.toFinePaymentEntity(gateway, user, amount, fines)`

Builds a payment with: user, no subscription, type `FINE`, the gateway, the summed amount, currency `INR`, a `TXN-<uuid>` transaction id (same scheme as `toEntity`), status `PENDING`, description "Library fine payment (N fine(s))", and `initiatedPaymentAt = now`. All other mapper methods are unchanged. `toResponse` already null-guards the subscription.

### 7.5 `PaymentRepository`

Added `Page<Payment> findByPaymentType(PaymentType, Pageable)`. All other methods are unchanged and work for fine payments.

---

## 8. Online fine payment

### 8.1 Flow

```
Member                     PaymentServiceImpl                 FineService
  | POST /api/fines/pay            |                                |
  |------------------------------->| lockPayableFines ------------->| lock rows, check owner,
  |                                |                                | PENDING, no payment in flight
  |                                | amount = sum(fines)            |
  |                                | save Payment (type FINE)       |
  |                                | attachPayment ---------------->| fine.payment = payment
  |                                | strategy.createPayment         |
  |<-------------------------------| order + payment link           |
  | pays on Razorpay / Stripe      |                                |
  |                                |                                |
Gateway webhook or POST verify     |                                |
  |------------------------------->| handlePaymentStatus(CONFIRMED) |
  |                                | settleFinesForPayment -------->| PENDING -> PAID,
  |                                |                                | source ONLINE_PAYMENT
```

### 8.2 Rules

| Rule | Behaviour |
|---|---|
| Amount | Always the server-side sum of the fines. The client never sends an amount |
| Selection | Either `fineIds` or `payAllPending = true`, never both and never neither (400) |
| Duplicate ids | Removed before the lookup |
| Missing fine | 404 |
| Ownership | Another user's fine returns 403 |
| Status | Every fine must be `PENDING`, else 400 |
| Double payment | A fine whose latest payment is `PENDING` or `PROCESSING` is rejected with 400 |
| Pay all with none pending | 400 |
| Locking | Fines are locked ordered by id, so two concurrent requests cannot create two orders for the same fine |
| Success | Webhook or verify marks fines `PAID`, sets `settledDate` and `settlementSource = ONLINE_PAYMENT` |
| Failure, cancel, expiry | Fines stay `PENDING` and can be paid again |
| Currency | INR |

### 8.3 Idempotency

- `handlePaymentStatus` returns early when the payment is already `CONFIRMED`, so a duplicate webhook or verify never reaches `settleFinesForPayment` a second time.
- `settleFinesForPayment` only changes fines that are still `PENDING`. Others are logged and skipped.
- If a confirmed payment finds no pending fines, an error is logged for manual follow-up. The payment is still confirmed, so the webhook does not loop on retries.
- The payment row is locked (`...ForUpdate`) before any status change.

### 8.4 Edge cases

| Case | Behaviour |
|---|---|
| Duplicate webhook or verify | No-op, returns the confirmed result |
| Payment cancelled, expired or failed | Fines stay `PENDING` |
| Abandoned `PENDING` payment | Cancelled after 30 minutes by the existing job, which frees the fines |
| Stripe payment stuck in `PROCESSING` | Stays in flight until its webhook arrives. The fine cannot be paid again and an admin cannot settle it. The stale job only cancels `PENDING`, so add `PROCESSING` to it if you want faster release |
| Admin waives a fine mid-payment | Blocked with 400 while the payment is in flight |
| Member has no pending fines | 400 |
| Fine amount changes between order and payment | Cannot happen, amounts are immutable |
| Gateway call fails while creating the order | The exception rolls back the payment row and the fine links |
| Payment confirmed after it was already cancelled | Existing behaviour: the update is ignored, money is taken but fines stay `PENDING`. Reconcile manually. Refunds are out of scope |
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
| POST | `/api/fines/pay` | 201 | 400, 403, 404 | Create an online payment for fines |
| POST | existing payments verify endpoint | 200 | | Verify the fine payment (reused) |

### 9.2 Admin

| Method | Path | Success | Error codes | Purpose |
|---|---|---|---|---|
| POST | `/api/admin/book-loans/users/{userId}` | 201 | 400, 403, 404 | Check out for a user |
| PATCH | `/api/admin/book-loans/{loanId}/return` | 200 | 400, 403, 404 | Return (good or damaged) |
| PATCH | `/api/admin/book-loans/{loanId}/lost` | 200 | 400, 403, 404 | Report lost |
| GET | `/api/admin/book-loans/{loanId}` | 200 | 403, 404 | Loan by id |
| GET | `/api/admin/book-loans/search` | 200 | 400, 403 | Search loans |
| GET | `/api/admin/book-loans/users/{userId}?status=` | 200 | 400, 403, 404 | A user's loans |
| GET | `/api/admin/book-loans/overdue` | 200 | 400, 403 | Overdue loans |
| GET | `/api/admin/fines?status=` | 200 | 400, 403 | All fines |
| GET | `/api/admin/fines/{fineId}` | 200 | 403, 404 | Fine by id |
| GET | `/api/admin/fines/users/{userId}?status=` | 200 | 400, 403, 404 | A user's fines |
| GET | `/api/admin/fines/users/{userId}/summary` | 200 | 403, 404 | A user's fine summary |
| GET | `/api/admin/fines/loans/{loanId}` | 200 | 403 | Fines of a loan |
| PATCH | `/api/admin/fines/{fineId}/pay` | 200 | 400, 403, 404 | Desk payment |
| PATCH | `/api/admin/fines/{fineId}/waive` | 200 | 400, 403, 404 | Waive |
| GET | `/api/admin/payments?paymentType=` | 200 | | Payments, filterable to `FINE` |

Webhooks are unchanged: `/api/payments/webhook/razorpay` and `/api/payments/webhook/stripe`. No new public paths were added.

Route notes: literal paths (`/search`, `/overdue`, `/fines`, `/users/...`, `/loans/...`) never clash with `/{id}` paths because of segment count or literal priority.

### 9.3 Defaults

- Page size 10.
- Loans: sort `checkoutDate` descending (overdue list: `dueDate` ascending).
- Fines: sort `createdAt` descending.
- All responses use `SuccessResponse<T>`: `new SuccessResponse<>(true, message, data, LocalDateTime.now(), status)`.

### 9.4 Success messages

| Endpoint | Message |
|---|---|
| Checkout (member, admin) | "Book checked out successfully" |
| Renew | "Book loan renewed successfully" |
| Return | "Book checked in successfully" |
| Lost | "Book loan marked as lost" |
| Loan reads | "Book loan retrieved successfully", "Book loans retrieved successfully", "Book loans search completed successfully", "Overdue loans retrieved successfully" |
| Fine reads | "Fines retrieved successfully", "Fine retrieved successfully", "Fine summary retrieved successfully" |
| Pay fines | "Fine payment order created successfully" |
| Desk pay, waive | "Fine marked as paid", "Fine waived" |

---

## 10. DTOs

**`CreateBookLoanRequest`**: `bookId`, `requestedDurationDays` (5 to 50). Existing.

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

**`CreateFinePaymentRequest`**:

| Field | Rules |
|---|---|
| `paymentGateway` | `@NotNull` |
| `fineIds` | Optional list of fine ids |
| `payAllPending` | Optional boolean. Exactly one of `fineIds` and `payAllPending` must be used |

**`FineResponse`**: `id`, `userId`, `bookLoanId`, `bookTitle`, `type`, `amount`, `status`, `reason`, `settledDate`, `settlementSource`, `paymentId`, `createdAt`. `createdAt` is `Instant`, so change it if `BaseEntity` uses another type.

**`FineSummaryResponse`**: `totalPending` (BigDecimal), `pendingCount` (long), `borrowingBlocked` (boolean).

Example summary response:

```json
{
  "success": true,
  "message": "Fine summary retrieved successfully",
  "data": { "totalPending": 125.00, "pendingCount": 2, "borrowingBlocked": true },
  "timestamp": "2026-12-11T10:30:00",
  "status": 200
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
| `findWithDetailsById(id)` | Fine with loan and book (graph) |
| `findAllByIdForUpdate(ids)` | Lock several fines, ordered by id |
| `findPendingByUserForUpdate(userId)` | Lock all pending fines of a user, ordered by id |
| `findByPaymentIdForUpdate(paymentId)` | Lock the fines of a payment, ordered by id |
| `findByBookLoan_Id(loanId)` | Fines of a loan (graph) |
| `search(status, pageable)` | Admin list (graph, count query) |
| `findByUser(userId, status, pageable)` | User list (graph, count query) |
| `sumPendingByUser(userId)` | Pending total, null when none |

`sumPendingByUser` uses a plain `sum(...)` instead of `coalesce(sum(...), 0)` because mixing a decimal sum with an integer literal can fail type checks in Hibernate 6. The service converts null to `0.00`.

Optional index for members with many fines: `CREATE INDEX idx_fine_user_created ON fines (user_id, created_at DESC);`

### 11.2 `PaymentRepository`

Existing methods are unchanged. Added `findByPaymentType(PaymentType, Pageable)`.

### 11.3 `BookLoanRepository` (not shared, required)

- `ACTIVE_STATUSES` must be exactly `CHECKED_OUT` and `OVERDUE`.
- `countOverDueBookLoanByUser` and `BookLoanSpecifications.overdue()` must filter on status `CHECKED_OUT` or `OVERDUE` **and** `actualReturnDate IS NULL`, plus a due date before now. Otherwise a lost loan (no return date) counts as overdue forever.

---

## 12. Mappers

**`FineMapper`** (`@Component`): `toResponse(Fine)` and `toResponseList(List<Fine>)`. Reads `user.id`, `bookLoan.id`, `bookLoan.book.title`, `settlementSource`, `payment.id` (null-safe) and `createdAt`. No `toEntity`, because fines are created only by the service. Lazy reads need a transaction, which the service methods provide.

**`PaymentMapper`**: `toFinePaymentEntity` added (section 7.4). Existing methods unchanged.

---

## 13. Swagger and `OpenApiConfig`

- One OpenAPI document. Tags are assigned from URL prefixes in the `MODULES` list, so controllers carry no `@Tag`.
- `bearerAuth` is added automatically to every operation that is not in `PUBLIC_PATHS` or `PUBLIC_WEBHOOK_PATHS`, so controllers carry no `@SecurityRequirement`. Keeping both would list it twice.
- New modules:

| Group | Tag | Prefix |
|---|---|---|
| Member API | My Book Loans | `/api/book-loans` |
| Member API | My Fines | `/api/fines` |
| Admin API | Manage Book Loans | `/api/admin/book-loans` |
| Admin API | Manage Fines | `/api/admin/fines` |

- Matching is `path.equals(prefix) || path.startsWith(prefix + "/")`, so `/api/books` never matches `/api/book-loans`.
- Every operation documents its success and error codes with `@ApiResponses`. The rules for checkout, renewal, return, lost and online payment are written in the `@Operation` descriptions.

---

## 14. Security rules

```java
.authorizeHttpRequests(auth -> auth
        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
        .requestMatchers("/api/payments/webhook/**").permitAll()      // gateway signature protects these
        .requestMatchers("/api/admin/**").hasRole("ADMIN")
        .requestMatchers("/api/book-loans/**", "/api/fines/**").authenticated()
        .anyRequest().authenticated()
)
```

Keep the admin rule above the general ones. No new public paths were added, because the existing verify endpoint and both webhooks are reused.

---

## 15. Error catalogue

| HTTP | Message | Where |
|---|---|---|
| 400 | Loan duration must be between 5 and 50 days | Checkout |
| 400 | Book loan is not active. Current status: X | Return, lost |
| 400 | A damage charge greater than 0 is required for a damaged book | Return |
| 400 | Damage charge is only allowed when the book condition is DAMAGED | Return |
| 400 | A replacement charge greater than 0 is required for a lost book | Lost |
| 400 | Notes cannot exceed 1000 characters | Return, lost |
| 400 | Renewal would exceed the maximum loan duration of 50 days | Renew |
| 400 | Invalid sort field: x | All list methods |
| 400 | X fine already exists for loan N | Recording fines |
| 400 | Fine is not pending. Current status: X | Desk pay, waive |
| 400 | An online payment is in progress for this fine. Wait for it to finish or expire | Desk pay, waive |
| 400 | Provide either fineIds or payAllPending = true, not both and not neither | Online payment |
| 400 | You have no pending fines to pay | Online payment |
| 400 | Fine N is not pending. Current status: X | Online payment |
| 400 | A payment is already in progress for fine N | Online payment |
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
| 404 | No active subscription found for user id: N | Checkout, renew |
| 404 | Book not found with id: N | Checkout, return |
| 404 | Book Loan with id N not found | Loan reads, return, lost, renew |
| 404 | User not found with id: N / with username: x | Several |
| 404 | Fine with id N not found | Fine reads, settlement |
| 404 | One or more fines were not found | Online payment |

Mapping: `ValidationException` is 400, `ForbiddenException` is 403, `NotFoundException` is 404. Make sure your `@RestControllerAdvice` maps them that way.

---

## 16. Transactions and locking

- Class-level `@Transactional(readOnly = true)` on the loan and fine services, with `@Transactional` on every write. `PaymentServiceImpl` marks each method individually.
- Pessimistic write locks on the book, loan, fine and payment rows before they change.
- Fines are recorded inside the loan transaction, so a loan change and its fines commit or roll back together.
- Lock order for fine payments: fines are always locked ordered by id. Creation locks fines first and then inserts a new payment row. Settlement locks the payment first, then its fines. Creation never waits on an existing payment lock (it only reads the old payment's status), so the two cannot deadlock.
- Stock changes only on checkout (decrement) and good return (increment).

---

## 17. Database changes

Full file: `sql/V1__fines_and_fine_payments.sql`. Summary:

| Part | When | What |
|---|---|---|
| A | Fresh install | `CREATE TABLE fines` with all columns, constraints and indexes |
| B | Fines table already exists | Add `payment_id` and `settlement_source`, FK, index, and backfill settled rows (`WAIVED` becomes `ADMIN_WAIVER`, `PAID` becomes `ADMIN_DESK`) |
| C | Always | `payments.subscription_id` nullable. MySQL: `MODIFY subscription_id BIGINT NULL`. PostgreSQL: `DROP NOT NULL`. Add `FINE` to any `payment_type` check. Optional check that membership payments keep a subscription |
| D | Only if the earlier migration put fine columns on `books_loan` | Drop `overdue_fine`, `damage_fine`, `lost_fine`, `fine_status`, `fine_settled_date` and their indexes |

The backfill matters. Without it, existing `PAID` or `WAIVED` fines have no source, and `isSettlementValid()` would reject any later update to them.

Syntax is MySQL. Table names (`users`, `books_loan`, `payments`) are assumed.

---

## 18. Changes needed in files not shared

Full details: `docs/REQUIRED_CHANGES_IN_FILES_NOT_SHARED.md`.

1. **`PaymentType`**: add `FINE`.
2. **`Payment` entity**: remove `@NotNull`, `optional = false` and `nullable = false` from `subscription`.
3. **Razorpay and Stripe strategies**: find every `getSubscription()` use (description, plan name, metadata). Branch on `PaymentType.FINE` or a `NullPointerException` occurs on fine payments.
4. **Admin payments controller**: add `@RequestParam(required = false) PaymentType paymentType` and call `getAllPayments(paymentType, pageable)`. Make `PaymentResponse` show `paymentType` (it already does).
5. **`BookLoanRepository` and `BookLoanSpecifications`**: the status and return-date conditions in section 11.3.
6. **Any `join p.subscription` query**: change to `left join`, or fine payments are dropped from results.
7. **`BookLoanResponse` and `BookLoanMapper`**: remove any fine fields added earlier.

---

## 19. Assumptions

These were verified against the files you shared:

- `PaymentMapper.toEntity` sets user, subscription, type, gateway, amount, currency, a `TXN-<uuid>` id, `PENDING` status, description and `initiatedPaymentAt`. The fine version follows the same pattern.
- `PaymentResponse` includes `paymentType` and a nullable subscription id.
- `PaymentRepository` has the lock queries used by verify and the webhooks.

These are still assumptions:

1. `Payment.subscription` is nullable after the change in section 18.
2. The gateway strategies do not dereference the subscription (check section 18, item 3).
3. `BaseEntity.getCreatedAt()` returns `Instant`.
4. `SuccessResponse` constructor order is `(success, message, data, timestamp, status)`.
5. `AuthService.getCurrentUser()` returns an object with `id()`.
6. `Book` has `getTitle()`, `getActive()`, `getAvailableCopies()` and `setAvailableCopies(...)`.
7. Currency is INR.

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
- Damaged return: no restock, `DAMAGE` fine, plus `OVERDUE` if late.
- Lost: no restock, `LOST` fine, plus `OVERDUE` if late, `actualReturnDate` null.
- Second return or lost on the same loan: 400.
- A `LOST` loan does not count as overdue and does not block the member by itself.

**Fines**
- Member with a `PENDING` fine cannot check out or renew (403). After pay or waive, they can.
- Desk pay sets `PAID`, `ADMIN_DESK`, `settledDate`. Waive sets `WAIVED`, `ADMIN_WAIVER`.
- Settling a non-pending fine: 400.
- Summary shows the right total, count and `borrowingBlocked`.
- A page of 10 fines runs about 2 SQL statements.

**Online payment**
- `fineIds` and `payAllPending` both set, or neither: 400.
- Someone else's fine: 403. Unknown id: 404. Already paid fine: 400.
- Order amount equals the sum of fines. Client cannot change it.
- Second order while the first is `PENDING`: 400.
- Webhook then verify (and the reverse, and a duplicate webhook): fines settle once.
- Cancel or expire: fines stay `PENDING`, new order allowed.
- Admin pay or waive during an in-flight payment: 400.
- Stale job cancels a 30 minute old `PENDING` fine payment, and the fine can be paid again.
- Admin payments list with `paymentType=FINE` shows only fine payments.

---

## 21. Known gaps

1. **Stock:** damaged and lost copies leave `availableCopies` untouched. If `Book` has `totalCopies`, decrement it in those branches.
2. **`OVERDUE` status** is never written. Overdue is computed from `dueDate`, so `?status=OVERDUE` returns nothing without a scheduled job.
3. **`BookLoanType`** is not updated on renew or return.
4. **Overdue fines** are only calculated when the loan closes. A running `estimatedFine` could be added to the loan response.
5. **Lost book later found:** `LOST` is terminal, there is no reversal flow.
6. **Waiver audit:** no waiver reason and no record of which admin waived. A `waiverReason` and `settledBy` would close this.
7. **Stripe `PROCESSING`** fine payments are not released by the stale job (section 8.4).
8. **Late confirmation** of a cancelled payment is ignored, with no automatic refund.
9. **Refunds and partial payments** of a single fine are out of scope.
10. **Fine policy values** are constants. Move them to `@ConfigurationProperties` if they must change without a deploy.
11. **Fine payment history:** `Fine.payment` keeps only the latest attempt. A join table would keep every attempt.
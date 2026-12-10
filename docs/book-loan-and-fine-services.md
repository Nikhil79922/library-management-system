# BookLoan, Fine and Fine Payment: Details

Package root: `com.nikkssy.library_management`
Stack: Spring Boot 3 (jakarta.*), Spring Data JPA, Spring Security (JWT), springdoc OpenAPI, Lombok. Mappers are hand-written `@Component` classes.

---

## 1. Overview

| Service | Responsibility |
|---|---|
| `BookLoanService` (`BookLoanServiceImpl`) | Checkout, renewal, return (good or damaged), lost reporting, loan queries |
| `FineService` (`FineServiceImpl`) | Recording fines, settling them (desk, waiver or online), fine queries, summaries |
| `PaymentService` (`PaymentServiceImpl`) | Existing gateway flow (Razorpay, Stripe). Now also creates payments for fines |

**Dependency direction (one way only):**

```
BookLoanServiceImpl ──► FineService
PaymentServiceImpl  ──► FineService
```

`FineServiceImpl` must never inject `BookLoanService` or `PaymentService`. It only uses the `Payment` entity and `PaymentStatus` enum, never the service.

**Core business rule:** a member with any `PENDING` fine cannot check out or renew. The fine must be paid (desk or online) or waived first.

---

## 2. Data model

### 2.1 `BookLoan` (table `books_loan`)

| Field | Type | Notes |
|---|---|---|
| `id` | Long | Identity |
| `user`, `book` | `Users`, `Book` | Lazy, required |
| `type` | `BookLoanType` | `CHECKOUT`, `RENEWAL`, `RETURN`. Not updated on renew or return today |
| `status` | `BookLoanStatus` | `CHECKED_OUT`, `RETURNED`, `OVERDUE`, `LOST`, `DAMAGED` |
| `checkoutDate` | Instant | `@PastOrPresent` |
| `loanDurationDays` | Integer | 5 to 50 (also a DB `CHECK`) |
| `dueDate` | Instant | Must equal `checkoutDate + loanDurationDays` |
| `actualReturnDate` | Instant | Set on return. Not set for lost books |
| `renewalCount`, `maxRenewalCount` | Integer | `renewalCount <= maxRenewalCount` |
| `notes` | String(1000) | Appended to, never overwritten |

Derived: `isOverdue()` is true only for `CHECKED_OUT` or `OVERDUE` loans with no return date and a passed due date. `getOverdueDays()` returns whole days late, or 0.

### 2.2 `Fine` (table `fines`)

| Field | Type | Notes |
|---|---|---|
| `id` | Long | Identity |
| `user` | `Users` | The member who owes the fine |
| `bookLoan` | `BookLoan` | The loan that caused it |
| `type` | `FineType` | `OVERDUE`, `DAMAGE`, `LOST` |
| `amount` | BigDecimal(10,2) | Greater than 0. Never changes after creation |
| `status` | `FineStatus` | `PENDING`, `PAID`, `WAIVED` |
| `reason` | String(500) | Free text |
| `settledDate` | Instant | Set when paid or waived |
| `settlementSource` | `FineSettlementSource` | `ADMIN_DESK`, `ONLINE_PAYMENT`, `ADMIN_WAIVER`. Null while pending |
| `payment` | `Payment` | Latest online payment attempt for this fine. Null if none |

Constraints and indexes:

- Unique `(book_loan_id, type)`: one fine of each type per loan, so a double click cannot create duplicates.
- Indexes: `(user_id, status)`, `status`, `book_loan_id`, `payment_id`.
- "No fine" is the absence of a row. There is no `NONE` status.
- Consistency rule: a `PENDING` fine has no `settledDate` and no `settlementSource`. A `PAID` or `WAIVED` fine has both.

### 2.3 Fine to Payment link

`Fine.payment` points to the **latest** payment attempt. One payment can cover many fines (a "pay all" payment), so the relation is many fines to one payment.

- `Payment.paymentType = FINE` marks fine payments. Subscription payments stay `MEMBERSHIP`.
- `Payment.subscription` is null for fine payments.
- `Payment.amount` always equals the sum of the linked fines, computed on the server.
- If a payment is cancelled, expires or fails, the fines stay `PENDING`. A retry overwrites `Fine.payment` with the new attempt. The old `Payment` row keeps its own history.

### 2.4 Enums

| Enum | Values |
|---|---|
| `BookLoanStatus` | `CHECKED_OUT`, `RETURNED`, `OVERDUE`, `LOST`, `DAMAGED` |
| `BookLoanType` | `CHECKOUT`, `RENEWAL`, `RETURN` |
| `BookCondition` | `GOOD`, `DAMAGED` |
| `FineType` | `OVERDUE`, `DAMAGE`, `LOST` |
| `FineStatus` | `PENDING`, `PAID`, `WAIVED` |
| `FineSettlementSource` | `ADMIN_DESK`, `ONLINE_PAYMENT`, `ADMIN_WAIVER` |
| `PaymentType` | `MEMBERSHIP`, `FINE` (new) |

`BookLoanRepository.ACTIVE_STATUSES` must be exactly `CHECKED_OUT` and `OVERDUE`.

---

## 3. Policy constants

| Constant | Value |
|---|---|
| `MAX_RENEWALS` | 2 |
| `RENEWAL_EXTENSION_DAYS` | 7 |
| `MIN_LOAN_DAYS` / `MAX_LOAN_DAYS` | 5 / 50 |
| `MAX_NOTES_LENGTH` | 1000 |
| `FINE_PER_DAY` (INR) | 5.00 |
| `MAX_OVERDUE_FINE` (INR) | 500.00 |

Overdue fine: `min(5.00 x ceil(secondsLate / 86400), 500.00)`. Any part of a day counts as a full day. If the cap applies, the fine reason says "(fine capped)". Damage and lost charges are entered by the admin.

---

## 4. `BookLoanService`

### 4.1 Methods

| Method | Who | Purpose |
|---|---|---|
| `checkOutBook(CreateBookLoanRequest)` | Member | Check out for the logged-in user |
| `checkOutBookForUser(userId, CreateBookLoanRequest)` | Admin | Check out on behalf of a user |
| `checkInBook(loanId, ReturnBookLoanRequest)` | Admin | Return a book (good or damaged). Body optional |
| `markAsLost(loanId, MarkLostRequest)` | Admin | Report a loan as lost |
| `renewCheckOut(loanId)` | Member | Extend the due date by 7 days |
| `getLoanById`, `getMyBookLoans`, `getBookLoans`, `getUserBookLoans`, `getOverdueLoans` | Member or admin | Queries |

### 4.2 Checkout rules (in order, first failure stops)

| # | Check | Failure |
|---|---|---|
| 1 | Duration between 5 and 50 days | 400 |
| 2 | User account enabled | 403 |
| 3 | Active subscription exists | 404 |
| 4 | Subscription valid (not expired) | 403 |
| 5 | No overdue loans | 403 |
| 6 | No `PENDING` fines | 403 |
| 7 | Book exists (row locked) | 404 |
| 8 | Book is active | 403 |
| 9 | `availableCopies > 0` | 403 |
| 10 | Same book not already checked out by this user | 403 |
| 11 | Active loans below the plan's `maxBooksAllowed` | 403 |

On success the loan is created as `CHECKED_OUT` with `maxRenewalCount = 2` and `availableCopies` drops by 1.

### 4.3 Return (`checkInBook`)

The loan must be `CHECKED_OUT` or `OVERDUE`, otherwise 400.

| Condition | Result |
|---|---|
| `GOOD` or omitted | Status `RETURNED`, copy restocked. A `damageFine` in the request is rejected with 400 |
| `DAMAGED` | `damageFine` above 0 required. Status `DAMAGED`, copy **not** restocked, `DAMAGE` fine recorded |

In both cases: `actualReturnDate` is set, an `OVERDUE` fine is recorded if late, and notes are appended as `[Return] ...`.

### 4.4 Lost (`markAsLost`)

Loan must be `CHECKED_OUT` or `OVERDUE`. `replacementCharge` above 0 is required. The overdue fine up to now is recorded, then a `LOST` fine. Status becomes `LOST`, the copy is **not** restocked and `actualReturnDate` stays null. Notes are appended as `[Lost] ...`.

### 4.5 Renewal (`renewCheckOut`)

| # | Check | Failure |
|---|---|---|
| 1 | Loan belongs to the current user | 403 |
| 2 | Active subscription exists | 404 |
| 3 | Subscription valid | 403 |
| 4 | Status `CHECKED_OUT` and not overdue | 403 |
| 5 | No `PENDING` fines | 403 |
| 6 | `renewalCount < maxRenewalCount` | 403 |
| 7 | New duration (`current + 7`) at most 50 days | 400 |

On success: `loanDurationDays += 7`, `dueDate = checkoutDate + newDuration`, `renewalCount += 1`.

### 4.6 Sorting

Allowed: `id`, `checkoutDate`, `dueDate`, `actualReturnDate`, `status`, `loanDurationDays`, `renewalCount`. Anything else returns 400.

---

## 5. `FineService`

### 5.1 Methods

| Method | Who | Purpose |
|---|---|---|
| `recordFine(loan, type, amount, reason)` | Internal | Create a `PENDING` fine. Ignores non-positive amounts. 400 if that type already exists on the loan |
| `recordOverdueFine(loan, until)` | Internal | Compute the late fine and record it if above 0 |
| `hasPendingFines(userId)` | Internal | Used by checkout and renewal |
| `getPendingTotal(userId)` | Internal | Sum of pending fines, `0.00` when none |
| `lockPayableFines(userId, fineIds, payAllPending)` | Internal (payments) | Lock and validate fines for an online payment |
| `attachPayment(fines, payment)` | Internal (payments) | Link the fines to the new payment |
| `settleFinesForPayment(payment)` | Internal (payments) | Mark linked fines `PAID` after a confirmed payment |
| `getMyFines`, `getMyFineSummary` | Member | Own fines and summary |
| `getFineById`, `getFines`, `getUserFines`, `getLoanFines`, `getUserFineSummary` | Admin | Queries |
| `payFine(fineId)`, `waiveFine(fineId)` | Admin | Desk payment or waiver |

### 5.2 Lifecycle

```
created by return or lost  ->  PENDING  ->  PAID    (desk or online)
                                  |
                                  +------>  WAIVED  (admin only)
```

- Only a `PENDING` fine can be settled. Anything else returns 400.
- Rows are locked (`findByIdForUpdate`) while settling, so two settlements cannot race.
- The amount never changes after creation.

### 5.3 What "waived" means

The library cancels the fine and the member does not pay it. It is an admin action for cases such as a late return caused by a hospital stay, a book that was already damaged at checkout, or a fine created by mistake.

| | `PAID` | `WAIVED` |
|---|---|---|
| Money collected | Yes | No |
| Fine still owed | No | No |
| Blocks borrowing | No, once all fines are cleared | No, once all fines are cleared |
| Set by | Admin at the desk, or online payment | Admin only |

The amount stays on the record, so reports can show collected versus waived money.

### 5.4 When fines are created

| Event | Fines recorded |
|---|---|
| Good return, on time | None |
| Good return, late | `OVERDUE` |
| Damaged return | `DAMAGE`, plus `OVERDUE` if late |
| Lost | `LOST`, plus `OVERDUE` if late |

### 5.5 Admin settlement while a payment is in flight

An admin cannot pay or waive a fine whose latest payment is `PENDING` or `PROCESSING`. The call returns 400 ("online payment in progress"). Once that payment is cancelled, expired or failed, the admin can settle it again. This prevents a member paying online for a fine that was waived a moment earlier.

### 5.6 Summary

`FineSummaryResponse` has `totalPending`, `pendingCount` and `borrowingBlocked` (true when `pendingCount > 0`).

### 5.7 N+1 safety

List queries use `@EntityGraph(attributePaths = {"bookLoan", "bookLoan.book"})` with explicit count queries, so a page of 10 costs 2 queries. `findByIdForUpdate` deliberately has no graph, because it would lock the joined loan and book rows. The user is never joined: the mapper only reads `user.getId()`, which comes from the foreign key.

### 5.8 Sorting

Allowed: `id`, `type`, `amount`, `status`, `settledDate`, `createdAt`.

---

## 6. Online fine payment

### 6.1 Flow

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

Create, verify and webhook all end in the shared `handlePaymentStatus`, which is where fines are settled.

### 6.2 Rules

| Rule | Behaviour |
|---|---|
| Amount | Always the server-side sum of the fines. The client never sends an amount |
| Selection | Either `fineIds` or `payAllPending = true`, never both and never neither (400) |
| Ownership | Another user's fine returns 403 |
| Missing fine | 404 |
| Status | Every fine must be `PENDING`, else 400 |
| Double payment | A fine whose latest payment is `PENDING` or `PROCESSING` is rejected with 400 |
| Locking | Fines are locked ordered by id, so two concurrent requests cannot create two orders for the same fine |
| Success | Webhook or verify marks fines `PAID`, sets `settledDate` and `settlementSource = ONLINE_PAYMENT` |
| Failure, cancel, expiry | Fines stay `PENDING` and can be paid again |
| Currency | INR |

### 6.3 Idempotency

- `handlePaymentStatus` returns early when the payment is already `CONFIRMED`, so a duplicate webhook or verify never reaches `settleFinesForPayment` a second time.
- `settleFinesForPayment` only changes fines that are still `PENDING`.
- The payment row is locked (`...ForUpdate`) before any status change.

### 6.4 Edge cases

| Case | Behaviour |
|---|---|
| Duplicate webhook or verify | No-op, returns the confirmed result |
| Payment cancelled, expired or failed | Fines stay `PENDING`. Stale pending payments are cancelled after 30 minutes by the existing job, which frees the fines |
| Admin waives a fine mid-payment | Blocked with 400 while the payment is in flight |
| Member has no pending fines | 400 |
| Fine amount changes between order and payment | Cannot happen, amounts are immutable |
| Gateway call fails while creating the order | The exception rolls back the payment row and the fine links |
| Payment confirmed after it was already cancelled | Existing behaviour: the update is ignored, so reconcile manually. Refunds are out of scope |
| Retry after a failed attempt | Allowed. `Fine.payment` points to the new attempt |

---

## 7. REST endpoints

### Member

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/book-loans` | Check out |
| PATCH | `/api/book-loans/{loanId}/renew` | Renew |
| GET | `/api/book-loans/me?status=` | My loans |
| GET | `/api/fines/me?status=` | My fines |
| GET | `/api/fines/me/summary` | Total owed and whether borrowing is blocked |
| POST | `/api/fines/pay` | Create an online payment for fines |
| POST | existing payments verify endpoint | Verify the fine payment (reused) |

### Admin

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/admin/book-loans/users/{userId}` | Check out for a user |
| PATCH | `/api/admin/book-loans/{loanId}/return` | Return (good or damaged) |
| PATCH | `/api/admin/book-loans/{loanId}/lost` | Report lost |
| GET | `/api/admin/book-loans/{loanId}` | Loan by id |
| GET | `/api/admin/book-loans/search` | Search loans |
| GET | `/api/admin/book-loans/users/{userId}?status=` | A user's loans |
| GET | `/api/admin/book-loans/overdue` | Overdue loans |
| GET | `/api/admin/fines?status=` | All fines |
| GET | `/api/admin/fines/{fineId}` | Fine by id |
| GET | `/api/admin/fines/users/{userId}?status=` | A user's fines |
| GET | `/api/admin/fines/users/{userId}/summary` | A user's fine summary |
| GET | `/api/admin/fines/loans/{loanId}` | Fines of a loan |
| PATCH | `/api/admin/fines/{fineId}/pay` | Desk payment |
| PATCH | `/api/admin/fines/{fineId}/waive` | Waive |
| GET | `/api/admin/payments?paymentType=` | Payments, filterable to `FINE` |

Webhooks are unchanged (`/api/payments/webhook/razorpay`, `/api/payments/webhook/stripe`). No new public paths were added.

Default paging is size 10. Loans sort by `checkoutDate` descending (overdue by `dueDate` ascending). Fines sort by `createdAt` descending.

---

## 8. DTOs

**`CreateBookLoanRequest`**: `bookId`, `requestedDurationDays` (5 to 50).

**`ReturnBookLoanRequest`** (body optional): `notes` (max 1000), `condition` (`GOOD` or `DAMAGED`, null means `GOOD`), `damageFine` (`>= 0.01`, required when `DAMAGED`, rejected when `GOOD`).

**`MarkLostRequest`**: `replacementCharge` (required, `>= 0.01`), `notes` (max 1000).

**`CreateFinePaymentRequest`**: `paymentGateway` (required), `fineIds` (optional list), `payAllPending` (optional boolean). Exactly one of the two selection fields must be used.

**`FineResponse`**: `id`, `userId`, `bookLoanId`, `bookTitle`, `type`, `amount`, `status`, `reason`, `settledDate`, `settlementSource`, `paymentId`, `createdAt`.

**`FineSummaryResponse`**: `totalPending`, `pendingCount`, `borrowingBlocked`.

All controllers return `ResponseEntity<SuccessResponse<T>>` built as `new SuccessResponse<>(true, message, data, LocalDateTime.now(), status)`.

---

## 9. Mappers

`FineMapper` is a hand-written `@Component` with `toResponse(Fine)` and `toResponseList(List<Fine>)`. It reads `user.id`, `bookLoan.id`, `bookLoan.book.title` and `payment.id` (null-safe). There is no `toEntity`, because fines are only created by the service. `PaymentMapper` gains `toFinePaymentEntity(...)`.

---

## 10. Error mapping

| Exception | HTTP | Used for |
|---|---|---|
| `ValidationException` | 400 | Bad duration, inactive loan, missing charges, invalid sort field, fine not pending, payment in progress, bad fine selection |
| `ForbiddenException` | 403 | Business rule blocks, ownership, inactive account |
| `NotFoundException` | 404 | Missing loan, book, user, fine or active subscription |

---

## 11. Transactions and locking

- Class-level `@Transactional(readOnly = true)`, with `@Transactional` on every write.
- Pessimistic locks on the book, loan, fine and payment rows before changes.
- Fines are recorded inside the loan transaction, so a loan change and its fines commit or roll back together.
- Fine payment creation locks fines first and then inserts a new payment. Settlement locks the payment first, then its fines. The create path never waits on an existing payment lock, so the two cannot deadlock.
- Stock changes only on checkout (decrement) and good return (increment).

---

## 12. Database changes

```sql
-- Fines: link to payment and record how a fine was settled
ALTER TABLE fines
    ADD COLUMN payment_id        BIGINT      NULL,
    ADD COLUMN settlement_source VARCHAR(20) NULL,
    ADD CONSTRAINT fk_fine_payment FOREIGN KEY (payment_id) REFERENCES payments (id);

CREATE INDEX idx_fine_payment ON fines (payment_id);

-- Backfill settled fines
UPDATE fines
SET settlement_source = CASE status WHEN 'WAIVED' THEN 'ADMIN_WAIVER' ELSE 'ADMIN_DESK' END
WHERE status <> 'PENDING';

-- Payments: fine payments have no subscription
ALTER TABLE payments ALTER COLUMN subscription_id DROP NOT NULL;
```

Adjust table names and syntax to your database. If `payment_type` has a DB check constraint, add `FINE` to it.

---

## 13. Repository conditions

- `countOverDueBookLoanByUser` and `BookLoanSpecifications.overdue()` must filter on status `CHECKED_OUT` or `OVERDUE` **and** `actualReturnDate IS NULL`, or a lost loan counts as overdue forever.
- `FineRepository.existsByUser_IdAndStatus` runs on every checkout and renewal, so keep the `(user_id, status)` index.
- `findAllByIdForUpdate`, `findPendingByUserForUpdate` and `findByPaymentIdForUpdate` order by id to keep lock order stable.

---

## 14. Assumptions about the Payments module

These were written without seeing every file, so check them:

1. `Payment` has setters `setUser`, `setPaymentType`, `setPaymentGateway`, `setAmount`, `setCurrency`, `setPaymentStatus`, `setSubscription`, and `subscription` is nullable.
2. `PaymentMapper.toEntity` generates `transactionId`. The fine version must copy that logic.
3. The Razorpay and Stripe strategies do not dereference `payment.getSubscription()` when creating the link (for description or metadata). If they do, branch on `PaymentType`.
4. `PaymentResponse` exposes `paymentType` so admins can tell fine payments apart.
5. Currency is INR.

---

## 15. Known gaps

1. **Stock:** damaged and lost copies leave `availableCopies` untouched. If `Book` has `totalCopies`, decrement it in those branches.
2. **`OVERDUE` status** is never written. Overdue is computed from `dueDate`, so `?status=OVERDUE` returns nothing without a scheduled job.
3. **`BookLoanType`** is not updated on renew or return.
4. **Overdue fines** are only calculated when the loan closes. A running `estimatedFine` could be added to the loan response.
5. **Lost book later found:** `LOST` is terminal, there is no reversal flow.
6. **Waiver audit:** no waiver reason and no record of which admin waived. A `waiverReason` and `settledBy` would close this.
7. **Refunds and partial payments** of a single fine are out of scope.
8. **Fine policy values** are constants. Move them to `@ConfigurationProperties` if they must change without a deploy.
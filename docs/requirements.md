# PayLink — Requirements Pack

## 1. Problem Summary

PayLink is a digital bill-payment platform that allows customers in Egypt to pay their utility bills, such as electricity, water, mobile and internet bills, using a digital wallet. Customers can use the platform directly or make payments through authorized agents.

The main problem PayLink aims to solve is the inconvenience of paying bills through traditional methods. Instead of having to visit different service providers or payment offices, customers can use one platform to manage and pay their bills.

However, handling digital payments involves more than simply transferring money. The system must communicate with different billers, each of which may use a different integration method and response format. It must also manage wallet balances, calculate fees, enforce payment limits, prevent duplicate transactions, and handle failed or delayed payment responses correctly.

PayLink must ensure that money is handled safely throughout the payment process. In particular, it must distinguish between available and held wallet funds, track every balance change, and avoid refunding a payment when its final status is still unknown.

The goal is to design a reliable and maintainable backend system that manages the complete bill-payment lifecycle, supports multiple billers, and can be extended with new integrations without requiring major changes to the rest of the system.

## 2. Stakeholders

- **Customers** → Register, manage their wallets, check bills, and make payments.
- **Agents** → Make payments on behalf of customers and earn commissions.
- **PayLink Administrators** → Manage billers, services, fees, limits, and system configurations.
- **Customer Support Employees** → Investigate payment issues and manage customer accounts.
- **Biller Companies** → Receive payment requests and provide payment confirmations or rejections.
- **Finance / Reconciliation Team** → Reconcile transactions with biller settlement files and investigate discrepancies.
- **Development and Operations Team** → Develop, maintain, deploy, and monitor the PayLink platform.

### 2.1 Project Team Roles and Responsibilities (Phase 1)

The following team members are responsible for leading the main areas of the PayLink project.

| Team Member | Role                          | Responsibilities                                                                                  |
| ----------- | ----------------------------- | ------------------------------------------------------------------------------------------------- |
| Yassin      | Requirements and Product Lead | Leads requirements analysis, documentation, prioritization, and product scope.                    |
| Yassin      | Quality and DevOps Lead       | Oversees quality assurance, testing strategy, CI/CD, and deployment practices.                    |
| Nour        | Architecture Lead             | Leads system architecture, technical design, architectural decisions, and component interactions. |

---

## 3. Functional Requirements: User Stories (Revised)

### Summary of changes

| #   | Change                                                                                                                                                                                                                                                                                                                                                                           |
| --- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | **US-04.2 AC3** (duplicate agent cash top-up credited once) is removed as a confirmed criterion. It is now **AMB-06**.                                                                                                                                                                                                                                                           |
| 2   | **US-10 AC4** (missing key is refused) is removed. It is now **AMB-12**.                                                                                                                                                                                                                                                                                                         |
| 3   | **US-02 AC2** is rewritten to verify only that the daily-limit check is satisfied after upgrade, not that the payment is accepted.                                                                                                                                                                                                                                               |
| 4   | **US-15.1 AC2** was checked against the brief. §2.2 step 6 says PayLink sends the payment to ElectroCo "with a unique reference", but this appears only in the walkthrough, not in an FR. It is kept as a narrow, observable criterion citing §2.2 step 6. The format, how it relates to the idempotency key, and whether it applies to other billers are flagged as **AMB-18**. |
| 5   | **US-13.2 AC1** now requires that the settlement record shows successful payment. A new AC covers a record that does not show success. What counts as proof is **AMB-15**.                                                                                                                                                                                                       |
| 6   | The Ambiguity Register is renumbered **AMB-01 to AMB-32** with no gaps (the old AMB-08 was missing). Every reference in the stories and coverage table is updated.                                                                                                                                                                                                               |
| 7   | The Coverage Check now has separate "Represented by stories" and "Fully specified" columns. **FR-27 stays unresolved** (AMB-30).                                                                                                                                                                                                                                                 |

Conventions are unchanged. Priorities are copied from Section 3.2. Numbers come only from the brief. **⚠ AMB-nn** points to the Ambiguity Register.

---

### Accounts and Wallet

**US-01 (FR-1), Must**
As a **new customer**, I want to **register an account**, so that **I can use PayLink to pay bills**.

- **AC1:** Given I am not registered, When I submit valid registration data, Then an account and a wallet are created and my verification level is "basic".
- **AC2:** Given I have registered, When I view my profile, Then my verification level shows "basic" and my daily payment limit is 5,000 EGP.
- **AC3:** Given I submit incomplete or invalid registration data, When I submit, Then no account is created and the response names each invalid field.
- **AC4:** Given an account already exists for my identifier, When I try to register again, Then registration is refused and no second account is created.
- ⚠ AMB-01

**US-02 (FR-2), Should**
As a **customer with a basic account**, I want to **be upgraded to verified**, so that **my limits are raised**.

- **AC1:** Given my level is "basic", When my account is upgraded, Then my level becomes "verified" and my daily limit becomes 30,000 EGP.
- **AC2 (revised):** Given my level is "basic" and a payment would take my day's total above 5,000 EGP, When the daily-limit check runs, Then that check fails. Given I have then been upgraded and the same payment keeps my day's total within 30,000 EGP, When the daily-limit check runs, Then that check passes. Other checks (balance, single-payment limits, velocity, blocked status) still apply and may still reject the payment.
- **AC3:** Given I am already "verified", When an upgrade is requested again, Then the level is unchanged and no error occurs.
- ⚠ AMB-02

**US-03 (FR-3), Must**
As a **customer**, I want to **view my available balance, held balance and transaction history**, so that **I know how much I can spend and where my money went**.

- **AC1:** Given I have a wallet, When I request my balance, Then the response shows available and held balances separately, in EGP with two decimals.
- **AC2:** Given a payment of 352.50 EGP is in FundsHeld, When I view my balance, Then available is reduced by 352.50 and held is increased by 352.50.
- **AC3:** Given I have wallet movements, When I request my history, Then each movement is listed with date, type, amount and the related payment reference where one exists.
- **AC4:** Given I have no movements, When I request my history, Then I receive an empty list, not an error.
- **AC5:** Given I am logged in, When I request another customer's balance or history, Then access is denied.
- ⚠ AMB-03

**US-04.1 (FR-4), Must**
As a **customer**, I want to **top up my wallet with a simulated card**, so that **I have funds to pay bills**.

- **AC1:** Given I have a wallet, When I submit a simulated card top-up of X EGP that the simulator approves, Then my available balance increases by X and a ledger entry records it.
- **AC2:** Given the simulated card is declined, When I submit a top-up, Then my balance is unchanged and no ledger entry is created.
- **AC3:** Given I submit a zero, negative or non-numeric amount, When I submit, Then it is rejected with a clear reason.
- ⚠ AMB-04

**US-04.2 (FR-4), Must**
As a **customer**, I want to **top up my wallet with cash through an agent**, so that **I can fund my wallet without a card**.

- **AC1:** Given an agent accepts X EGP cash for me, When the agent submits the top-up, Then my available balance increases by X and a ledger entry records it.
- **AC2:** Given the agent is not a valid agent account, When they submit a top-up, Then it is rejected and my balance is unchanged.
- _(Former AC3 removed. Behaviour for a repeated top-up request is not defined in the brief. See AMB-06.)_
- ⚠ AMB-05, ⚠ AMB-06

**US-05 (FR-5), Must**
As an **auditor/finance owner**, I want **every balance change recorded as a ledger entry and balances computed from the ledger**, so that **money movements are traceable and balances cannot be overwritten**.

- **AC1:** Given any balance-changing operation (top-up, hold, hold release, final charge, fee credit, commission credit, refund), When it completes, Then at least one ledger entry exists for it.
- **AC2:** Given a wallet with ledger entries, When its balance is requested, Then available and held equal the sums of the relevant entries.
- **AC3:** Given any system component, When it tries to set a balance without a ledger entry, Then no such operation exists in the module's public interface.
- **AC4:** Given all amounts, When they are stored or calculated, Then they use exact decimal types, never floating point (§2.6).
- **AC5:** Given concurrent operations on one wallet, When all have completed, Then the balance equals the sum of all ledger entries and is never negative.
- ⚠ AMB-07

### Biller Catalog

**US-06 (FR-6), Must**
As an **admin**, I want to **add, edit and disable billers and services**, so that **the catalog stays current without code changes**.

- **AC1:** Given I am an admin, When I add a biller with a service, required input fields, min/max amounts and status, Then it is stored and available to customers if active.
- **AC2:** Given an existing biller or service, When I edit its details, Then the changes are saved and returned by the catalog.
- **AC3:** Given an active biller, When I disable it, Then its status becomes "disabled".
- **AC4:** Given I am not an admin, When I attempt any of these actions, Then they are denied.
- **AC5:** Given any of these admin actions, When it completes, Then it is written to the audit log (see US-25).
- ⚠ AMB-08

**US-07 (FR-7), Must**
As a **customer**, I want to **see the list of billers and the input fields each requires**, so that **I know what to enter to pay a bill**.

- **AC1:** Given active billers exist, When I request the biller list, Then each biller is shown with its services.
- **AC2:** Given I select a service, When I request its details, Then the required fields are returned (e.g. meter number for electricity, phone number for mobile top-up) with min and max amount.
- **AC3:** Given a biller is disabled, When I request the list, Then it is not offered for payment.
- ⚠ AMB-08

### Payment Processing

**US-08 (FR-8), Must**
As a **customer**, I want to **run a bill inquiry and see the amount, fee and total before paying**, so that **I know exactly what I will be charged**.

- **AC1:** Given I enter a valid meter number for ElectroCo, When I request an inquiry and the biller returns 350.00 EGP, Then I see amount 350.00, fee 2.50 and total 352.50 EGP.
- **AC2:** Given I enter an invalid or unknown identifier, When I request an inquiry, Then I see a clear error and no payment is created.
- **AC3:** Given the biller does not answer an inquiry, When the timeout passes, Then I see a clear error and no funds are touched.
- **AC4:** Given an inquiry has been shown, When I view it, Then no hold or ledger entry has been created.
- ⚠ AMB-09

**US-09 (FR-9), Must**
As a **customer**, I want to **pay a bill from my wallet**, so that **I settle it without queuing**.

- **AC1:** Given sufficient funds, passing fraud checks, and a biller that confirms, When I pay, Then the payment moves Initiated → FundsHeld → SentToBiller → Completed.
- **AC2:** Given a Completed payment, When it finishes, Then the hold becomes a final charge, PayLink's fee income is credited, and ledger entries record each step.
- **AC3:** Given my available balance is below the total, When I pay, Then the payment moves to Rejected and no hold is created.
- **AC4:** Given two simultaneous payments from one wallet and a balance covering only one, When both arrive, Then exactly one succeeds, the other is Rejected, and the balance is never negative (§2.7 #4).
- **AC5:** Given the payment completed, When I check my wallet, Then the balance is reduced by the total once only.
- ⚠ AMB-10

**US-10 (FR-10), Must**
As a **customer using a slow mobile connection**, I want **a repeated request with the same idempotency key to return the original result**, so that **I am never charged twice**.

- **AC1:** Given I sent a payment with key K, When the app resends it with key K, Then no second payment is created and the original result is returned (§2.7 #1).
- **AC2:** Given the first request is still being processed, When a duplicate with key K arrives, Then only one payment is processed and one charge occurs.
- **AC3:** Given a payment was Rejected under key K, When the request is repeated with K, Then the same Rejected result is returned.
- _(Former AC4 removed. Behaviour for a request with no idempotency key is not defined in the brief. See AMB-12.)_
- ⚠ AMB-11, ⚠ AMB-12

**US-11 (FR-11), Must**
As a **system owner**, I want **payments to follow only the §2.5 lifecycle**, so that **a payment is always in exactly one valid state**.

- **AC1:** Given a payment in any state, When state is read, Then it is exactly one of: Initiated, FundsHeld, SentToBiller, Completed, Rejected, Failed, Unknown, Refunded.
- **AC2:** Given the allowed transitions are Initiated→FundsHeld, Initiated→Rejected, FundsHeld→SentToBiller, SentToBiller→Completed/Failed/Unknown, Unknown→Completed/Failed, Failed→Refunded, When any other transition is attempted, Then it is refused and the state is unchanged.
- **AC3:** Given a payment in Completed, Rejected or Refunded, When any transition is attempted, Then it is refused.
- **AC4:** Given a payment in Unknown, When no confirmation exists that the biller did not receive it, Then it is never automatically refunded.
- **AC5:** Given every transition, When it occurs, Then it is recorded with timestamp and cause.
- ⚠ AMB-30 (Completed is final, which conflicts with FR-27)

**US-12 (FR-12), Must**
As a **customer**, I want **my funds held before the biller is called and released if the payment fails**, so that **I never lose money on a failed payment**.

- **AC1:** Given a payment passes fraud checks with sufficient funds, When it enters FundsHeld, Then the total moves from available to held before any request to the biller.
- **AC2:** Given AquaCo refuses with an error code, When the payment moves to Failed, Then the hold is released to my available balance, the payment moves to Refunded, and I receive an SMS with a clear reason (§2.7 #3).
- **AC3:** Given a payment is Unknown, When I view my wallet, Then the amount remains held, not released.
- **AC4:** Given the hold is released, When ledger entries are checked, Then entries for both the hold and the release exist.

**US-13.1 (FR-13), Must**
As a **customer**, I want **a payment that times out to become Unknown with my money kept held**, so that **I am not wrongly charged or refunded when the outcome is uncertain**.

- **AC1:** Given ElectroCo takes 12 seconds, When the 10-second timeout passes, Then the payment becomes Unknown, funds stay held, and I am told it is being processed (§2.7 #2).
- **AC2:** Given an Unknown payment, When no result is known, Then it is re-queried after 1, 5 and 15 minutes (3 re-queries maximum).
- **AC3:** Given a re-query returns "confirmed", When processed, Then the payment becomes Completed (fee and commission rules apply as in US-09 and US-17).
- **AC4:** Given a re-query returns "refused", When processed, Then the payment becomes Failed, then Refunded with the hold released.
- **AC5:** Given all 3 re-queries yield no answer, When the last completes, Then the payment stays Unknown, still held, awaiting reconciliation.
- ⚠ AMB-13

**US-13.2 (FR-13), Must**
As a **support/finance owner**, I want **Unknown payments resolved by the settlement file**, so that **so that Unknown payments can be resolved when sufficient reconciliation evidence becomes available.**.

- **AC1 (revised):** Given an Unknown payment and the settlement file contains a record for it that shows the biller successfully received the payment, When reconciliation runs, Then the payment becomes Completed.
- **AC2 (new):** Given an Unknown payment and the settlement file contains a record for it that does not show successful receipt, When reconciliation runs, Then the payment is not moved to Completed. The resulting state is subject to AMB-15.
- **AC3:** Given an Unknown payment and the settlement file has no matching payment, When reconciliation runs, Then it becomes Failed, then Refunded with the hold released.
- ⚠ AMB-14, ⚠ AMB-15

**US-14 (FR-14), Must**
As a **system owner**, I want **TopUpNet's asynchronous callbacks accepted and duplicates ignored**, so that **a payment completes exactly once**.

- **AC1:** Given TopUpNet replied "accepted", When it calls back "success", Then the payment becomes Completed.
- **AC2:** Given TopUpNet calls back "failed", When processed, Then the payment becomes Failed, then Refunded with the hold released.
- **AC3:** Given a payment already Completed, When TopUpNet sends "success" a second time, Then no state or ledger change occurs and the duplicate is logged (§2.7 #6).
- **AC4:** Given a callback with a reference that matches no payment, When received, Then no change occurs and it is logged.
- ⚠ AMB-16

### Biller Integration

**US-15.1 (FR-15), Must**
As a **customer**, I want to **pay ElectroCo electricity bills**, so that **I can settle my electricity bill from my wallet**.

- **AC1:** Given a valid meter number, When I pay, Then the system uses REST/JSON, the biller confirms immediately, and the payment completes.
- **AC2 (revised):** Given a payment is sent to ElectroCo, When the request is made, Then it carries a unique reference (stated in §2.2 step 6 as part of the payment walkthrough, not as an FR). Its format and generation are implementation decisions, see AMB-18.
- **AC3:** Given ElectroCo refuses, When the response arrives, Then the payment becomes Failed.
- ⚠ AMB-18

**US-15.2 (FR-15), Must**
As a **customer**, I want to **pay AquaCo water bills**, so that **I can settle my water bill from my wallet**.

- **AC1:** Given a valid AquaCo account, When I pay, Then the system uses SOAP-style XML over HTTP and a response in 2 to 4 seconds is handled without timing out.
- **AC2:** Given a payment above the bill amount, When AquaCo rejects it, Then the payment becomes Failed and I am told the reason.
- **AC3:** Given an AquaCo error code, When it is received, Then it is mapped to a customer-readable reason.
- ⚠ AMB-17

**US-15.3 (FR-15), Must**
As a **customer**, I want to **top up my mobile through TopUpNet**, so that **I can recharge my phone from my wallet**.

- **AC1:** Given a valid phone number, When I pay, Then TopUpNet replies "accepted" and the payment stays SentToBiller until the callback arrives.
- **AC2:** Given the callback arrives, When processed, Then it follows US-14.
- ⚠ AMB-13

_NetCo batch is optional per FR-15 and has no story. See the Coverage Check._

### Fees and Commissions

**US-16.1 (FR-16), Must**
As a **customer**, I want a **fixed fee for electricity and water**, so that **I know exactly what I pay**.

- **AC1:** Given an electricity or water payment of any valid amount, When the fee is calculated, Then it is 2.50 EGP.
- **AC2:** Given a 350.00 EGP bill, When the total is shown, Then it is 352.50 EGP.
- **AC3:** Given the fee value, When it is read, Then it comes from configuration, not code.

**US-16.2 (FR-16), Must**
As a **customer**, I want a **percentage fee for mobile top-up**, so that **the fee scales with the top-up amount**.

- **AC1:** Given a top-up of 100.00 EGP, When the fee is calculated, Then it is 1.50 EGP (1.5%).
- **AC2:** Given a top-up of 50.00 EGP, When 1.5% is 0.75 EGP, Then the fee is the minimum 1.00 EGP.
- **AC3:** Given any top-up, When the fee is calculated, Then exact decimal arithmetic is used.
- ⚠ AMB-20

**US-16.3 (FR-16), Must**
As a **customer**, I want a **tiered fee for internet bills**, so that **small bills cost less**.

- **AC1:** Given an internet bill of 200.00 EGP, When the fee is calculated, Then it is 2 EGP.
- **AC2:** Given an internet bill of 200.01 EGP, When the fee is calculated, Then it is 4 EGP.
- **AC3:** Given an internet bill of 150.00 EGP, When the fee is calculated, Then it is 2 EGP.

**US-16.4 (FR-16), Must**
As a **marketing owner**, I want a **promotion period where one chosen biller has zero fee**, so that **we can run campaigns**.

- **AC1:** Given a promotion for biller B with start S and end E, When a payment to B is made between S and E, Then the fee is 0.
- **AC2:** Given the same promotion, When a payment to a different biller is made, Then its normal fee applies.
- **AC3:** Given a payment to B before S or after E, When the fee is calculated, Then the normal fee applies.
- **AC4:** Given the promotion, When it is configured, Then the biller and dates are set in configuration.
- ⚠ AMB-19

**US-17 (FR-17), Should**
As an **agent**, I want to **pay a bill on behalf of a customer and earn commission**, so that **I am rewarded for serving customers**.

- **AC1:** Given I am a valid agent, When I submit a payment for a customer, Then it is processed through the standard payment flow and linked to my agent ID.
- **AC2:** Given an agent payment completes with a fee of 2.50 EGP, When it reaches Completed, Then 1.00 EGP (40%) is credited to my wallet with a ledger entry.
- **AC3:** Given an agent payment that is Failed, Rejected or Unknown, When no completion occurs, Then no commission is credited.
- **AC4:** Given a promotion with zero fee, When an agent payment completes, Then the commission is 0.
- **AC5:** Given a non-agent payment, When it completes, Then no commission is credited.
- ⚠ AMB-21, ⚠ AMB-20

### Fraud Checks

**US-18.1 (FR-18), Must**
As a **system owner**, I want **payments outside the single-payment limits rejected**, so that **abnormal payments are stopped**.

- **AC1:** Given a payment below 5 EGP or above 10,000 EGP, When submitted, Then it moves to Rejected with a clear reason.
- **AC2:** Given a payment of exactly 5 EGP or 10,000 EGP, When submitted, Then this check passes.
- **AC3:** Given a rejection, When it occurs, Then no funds are held.
- ⚠ AMB-10, ⚠ AMB-22

**US-18.2 (FR-18), Must**
As a **system owner**, I want **payments that exceed the daily limit rejected**, so that **accounts stay within their verification level**.

- **AC1:** Given a basic account with 4,900 EGP paid today, When a 200 EGP payment is submitted, Then it is Rejected with a clear reason.
- **AC2:** Given a verified account, When payments reach beyond 30,000 EGP for the day, Then further payments are Rejected.
- **AC3:** Given a basic account with exactly 5,000 EGP reached, When a payment brings the total to exactly 5,000 EGP, Then it is allowed.
- ⚠ AMB-10, ⚠ AMB-32

**US-19 (FR-19), Should**
As a **system owner**, I want an **account blocked for 10 minutes after more than 5 payments in 60 seconds**, so that **automated abuse is limited**.

- **AC1:** Given 5 payments in 60 seconds, When a 6th is attempted within that window, Then the account is blocked for 10 minutes and the payment is Rejected.
- **AC2:** Given a velocity block, When I attempt a payment within the 10 minutes, Then it is Rejected with a clear reason.
- **AC3:** Given 10 minutes have passed, When I attempt a payment, Then the velocity block no longer applies.
- ⚠ AMB-23

### Support and Administration

**US-20 (FR-20), Must**
As a **support employee**, I want to **search a payment by reference and see its full history**, so that **I can investigate customer complaints**.

- **AC1:** Given a valid payment reference, When I search, Then the payment is returned with its current state.
- **AC2:** Given the payment, When I view history, Then I see all state transitions with time and cause.
- **AC3:** Given an unknown reference, When I search, Then I see "not found" without an error.
- **AC4:** Given I am not a support employee, When I search, Then access is denied.
- ⚠ AMB-24

**US-21 (FR-21), Should**
As a **support employee**, I want to **block and unblock an account**, so that **I can stop suspicious activity**.

- **AC1:** Given an active account, When I block it, Then its status is "blocked".
- **AC2:** Given a blocked account, When a payment is submitted, Then the fraud check rejects it.
- **AC3:** Given a blocked account, When I unblock it, Then payments are allowed again.
- **AC4:** Given block or unblock, When performed, Then it is written to the audit log with my identity.
- ⚠ AMB-25

### Notifications

**US-22 (FR-22), Must**
As a **customer**, I want an **SMS and push message on completion and on failure**, so that **I know the outcome of my payment**.

- **AC1:** Given a payment becomes Completed, When it completes, Then I receive an SMS and a push notification.
- **AC2:** Given a payment becomes Failed, When it fails, Then I receive an SMS and a push notification stating a clear reason.
- **AC3:** Given the SMS provider is down, When a payment completes, Then the payment still completes (§2.7 #5).
- **AC4:** Given a notification, When composed, Then it uses a message template.
- ⚠ AMB-26

**US-23 (FR-23), Should**
As a **system owner**, I want **failed notifications retried 3 times then marked undelivered**, so that **temporary outages do not lose messages**.

- **AC1:** Given an SMS or email send fails, When it fails, Then it is retried up to 3 times.
- **AC2:** Given a retry succeeds, When it succeeds, Then the notification is marked delivered and no further retries occur.
- **AC3:** Given all 3 retries fail, When the last fails, Then the notification is marked undelivered.
- **AC4:** Given the SMS provider outage, When it persists, Then the payment is unaffected (§2.7 #5).
- ⚠ AMB-27

**US-24 (FR-24), Should**
As an **admin**, I want to **edit fee and limit values without redeploying**, so that **business rules can change quickly**.

- **AC1:** Given I am an admin, When I change a configured fee or limit, Then the new value is applied to subsequent payments without a restart or redeployment.
- **AC2:** Given an invalid value (negative or non-numeric), When I submit, Then it is rejected and the old value remains.
- **AC3:** Given a change, When it is saved, Then it is written to the audit log with old value, new value and my identity.
- **AC4:** Given I am not an admin, When I attempt a change, Then access is denied.
- ⚠ AMB-28

### Audit, Reconciliation and Reporting

**US-25 (FR-25), Must**
As an **auditor**, I want **every money movement and admin action written to an audit log**, so that **I can see who did what, when and why**.

- **AC1:** Given any money movement, When it occurs, Then an audit record exists with who, when and why.
- **AC2:** Given any admin action (biller edits, fee/limit changes, blocks, upgrades), When performed, Then an audit record exists with the same fields.
- **AC3:** Given a sample of ledger entries, When compared to audit records, Then each has a matching record.
- **AC4:** Given an audit record, When read, Then it identifies the actor, timestamp and the reason or related payment reference.
- ⚠ AMB-29

**US-26 (FR-26), Should**
As a **support/finance employee**, I want a **daily reconciliation report from a settlement file**, so that **differences with billers are found**.

- **AC1:** Given a settlement file, When reconciliation runs, Then each biller payment is compared with PayLink's records and a report is produced.
- **AC2:** Given the file lists a payment that PayLink has as Failed, When compared, Then the difference is flagged for support review (§2.7 #7).
- **AC3:** Given all payments match, When the report is produced, Then it states that no differences were found.
- **AC4:** Given an Unknown payment, When the file resolves it, Then US-13.2 applies.
- ⚠ AMB-14, ⚠ AMB-15

**US-27 (FR-27), Could**
As a **customer**, I want to **request a refund of a completed payment, which support approves**, so that **errors can be corrected**.

- **AC1:** Given a Completed payment of mine, When I request a refund, Then a request is created and awaits support approval, with no money moved yet.
- **AC2:** Given a pending request, When support rejects it, Then no money moves and I am informed.
- **AC3:** Given a pending request, When support approves it, Then the refund is recorded in the ledger and the audit log. **Unresolved:** §2.5 makes Completed final and allows Refunded only from Failed, so the resulting payment state and money movement cannot be specified.
- **AC4:** Given a payment that is not Completed, When I request a refund, Then the request is refused.
- ⚠ **AMB-30 (blocking)**

**US-28 (FR-28), Could**
As an **admin**, I want to **view daily totals**, so that **I can monitor the business**.

- **AC1:** Given a chosen day, When I request totals, Then I see payments, fees earned, commissions paid, and failures per biller.
- **AC2:** Given Completed payments with fees, When totals are computed, Then fees earned equals the sum of fees on those payments.
- **AC3:** Given agent payments, When totals are computed, Then commissions paid equals the sum of agent credits.
- **AC4:** Given a day with no activity, When I request totals, Then zeros are shown.
- ⚠ AMB-31, ⚠ AMB-32

---

### Ambiguity Register (renumbered AMB-01 to AMB-32)

| ID     | FR        | Ambiguity / missing information                                                                                                                                                                | Proposed question for the instructor/stakeholder                                |
| ------ | --------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------- |
| AMB-01 | 1         | Registration fields, identifier (phone/email/national ID), uniqueness                                                                                                                          | What data is required and what is the unique identifier?                        |
| AMB-02 | 2         | Who upgrades a customer, on what evidence                                                                                                                                                      | Is upgrade manual by admin/support or an automated KYC simulation?              |
| AMB-03 | 3         | History scope (ledger vs payments), ordering, paging                                                                                                                                           | Should history show ledger entries or payments?                                 |
| AMB-04 | 4         | Top-up min/max, fees, and whether they count toward daily limits                                                                                                                               | Do §2.6 limits and fees apply to top-ups?                                       |
| AMB-05 | 4         | Which wallet funds an agent-cash top-up                                                                                                                                                        | Is the agent's wallet debited?                                                  |
| AMB-06 | 4         | **(moved from US-04.2 AC3)** Idempotency for top-ups is not defined; §2.7 #1 and FR-10 cover payments only                                                                                     | Must a repeated top-up request be credited once? If so, what key identifies it? |
| AMB-07 | 5         | Ledger entry fields and how holds appear in the ledger                                                                                                                                         | Minimum fields for an entry?                                                    |
| AMB-08 | 6, 7      | Admin definition; effect of disabling on in-flight payments; visibility of disabled billers                                                                                                    | Are disabled billers hidden or shown as unavailable?                            |
| AMB-09 | 8         | Inquiry for TopUpNet; NetCo has none; inquiry validity period                                                                                                                                  | Is amount entered by the customer for those billers?                            |
| AMB-10 | 9, 18     | Whether min/max and daily limit apply to bill amount or total (amount + fee)                                                                                                                   | Which value is compared to limits?                                              |
| AMB-11 | 10        | Key scope (per customer or global), retention period, same key with different payload                                                                                                          | Rules for idempotency keys?                                                     |
| AMB-12 | 10        | **(moved from US-10 AC4)** Behaviour when a payment request has no idempotency key is not defined                                                                                              | Is a missing key refused, or does the system generate one?                      |
| AMB-13 | 13, 15    | Timeout of a re-query; whether TopUpNet is subject to the 10 s timeout while awaiting callback                                                                                                 | Does the 10 s timeout apply to TopUpNet?                                        |
| AMB-14 | 13, 26    | Settlement file formats for ElectroCo/AquaCo/TopUpNet; matching key; difference categories beyond §2.7 #7; report format                                                                       | Provide file format and difference types.                                       |
| AMB-15 | 13, 26    | **(new)** What in a settlement record counts as evidence of success (a status field, an amount match, or mere presence); what happens to an Unknown payment whose record does not show success | Which fields prove success, and what is the outcome otherwise?                  |
| AMB-16 | 14        | Callback authentication, response to unknown reference, conflicting callbacks (success then failed)                                                                                            | How is the callback validated?                                                  |
| AMB-17 | 15        | AquaCo error codes and mapping to customer messages                                                                                                                                            | Provide the code list.                                                          |
| AMB-18 | 15        | **(new)** The "unique reference" appears only in §2.2 step 6 for ElectroCo. Format, generation, relation to the idempotency key, and applicability to other billers are not defined            | Is a unique biller reference required for every biller, and what is its format? |
| AMB-19 | 16        | Promotion boundaries inclusive?, time zone, overlapping promotions                                                                                                                             | Inclusive of end date?                                                          |
| AMB-20 | 16, 17    | Rounding mode for percentage fee and 40% commission                                                                                                                                            | Which rounding rule and precision?                                              |
| AMB-21 | 17        | Whose wallet is debited in an agent payment; how the customer is identified                                                                                                                    | Customer's wallet or agent's?                                                   |
| AMB-22 | 18        | Catalog of rejection reasons and message wording                                                                                                                                               | Required reason codes?                                                          |
| AMB-23 | 19        | Which payments count (rejected?), rolling window, treatment of the 6th                                                                                                                         | Exact velocity semantics?                                                       |
| AMB-24 | 20        | Which "reference" and what "full history" contains; support roles                                                                                                                              | Payment reference or biller reference?                                          |
| AMB-25 | 21        | Reason required for block; effect on in-flight payments; relation to velocity block                                                                                                            | Is a reason mandatory?                                                          |
| AMB-26 | 22        | Notifications for Unknown, Rejected, Refunded; push provider; language                                                                                                                         | Which states notify?                                                            |
| AMB-27 | 23        | "Retried 3 times": 3 retries after the first attempt or 3 attempts total; interval; push/email coverage                                                                                        | Intervals and count semantics?                                                  |
| AMB-28 | 24        | Which values are editable; effect on in-flight payments                                                                                                                                        | Full list of editable values?                                                   |
| AMB-29 | 25        | Source of "why"; retention; immutability                                                                                                                                                       | What counts as "why"?                                                           |
| AMB-30 | 11, 27    | **Blocking.** Completed is final and Refunded only follows Failed (§2.5), yet FR-27 refunds a Completed payment                                                                                | Is Completed→Refunded allowed, or is FR-27 a separate flow?                     |
| AMB-31 | 28        | Meaning of "payments" (count or amount), "failures", output format                                                                                                                             | Define each total.                                                              |
| AMB-32 | 9, 18, 28 | Definition of "day" and time zone                                                                                                                                                              | Calendar day in Egypt local time?                                               |

---

### Coverage Check

**Legend**

- **Represented by stories:** at least one user story with Given/When/Then criteria exists for the FR.
- **Fully specified:** every criterion can be tested from the brief alone, with no open ambiguity affecting it.

| FR    | Priority | User stories        | Represented by stories?        | Fully specified?                                       |
| ----- | -------- | ------------------- | ------------------------------ | ------------------------------------------------------ |
| FR-1  | Must     | US-01               | Yes                            | No (AMB-01)                                            |
| FR-2  | Should   | US-02               | Yes                            | No (AMB-02)                                            |
| FR-3  | Must     | US-03               | Yes                            | No (AMB-03)                                            |
| FR-4  | Must     | US-04.1, US-04.2    | Yes                            | No (AMB-04, 05, 06)                                    |
| FR-5  | Must     | US-05               | Yes                            | No (AMB-07)                                            |
| FR-6  | Must     | US-06               | Yes                            | No (AMB-08)                                            |
| FR-7  | Must     | US-07               | Yes                            | No (AMB-08)                                            |
| FR-8  | Must     | US-08               | Yes                            | No (AMB-09)                                            |
| FR-9  | Must     | US-09               | Yes                            | No (AMB-10)                                            |
| FR-10 | Must     | US-10               | Yes                            | No (AMB-11, 12)                                        |
| FR-11 | Must     | US-11               | Yes                            | **Yes** (§2.5 defines it fully; AMB-30 concerns FR-27) |
| FR-12 | Must     | US-12               | Yes                            | **Yes**                                                |
| FR-13 | Must     | US-13.1, US-13.2    | Yes                            | No (AMB-13, 14, 15)                                    |
| FR-14 | Must     | US-14               | Yes                            | No (AMB-16)                                            |
| FR-15 | Must     | US-15.1, 15.2, 15.3 | Yes (NetCo optional, no story) | No (AMB-13, 17, 18)                                    |
| FR-16 | Must     | US-16.1 to 16.4     | Yes                            | No (AMB-19, 20)                                        |
| FR-17 | Should   | US-17               | Yes                            | No (AMB-20, 21)                                        |
| FR-18 | Must     | US-18.1, US-18.2    | Yes                            | No (AMB-10, 22, 32)                                    |
| FR-19 | Should   | US-19               | Yes                            | No (AMB-23)                                            |
| FR-20 | Must     | US-20               | Yes                            | No (AMB-24)                                            |
| FR-21 | Should   | US-21               | Yes                            | No (AMB-25)                                            |
| FR-22 | Must     | US-22               | Yes                            | No (AMB-26)                                            |
| FR-23 | Should   | US-23               | Yes                            | No (AMB-27)                                            |
| FR-24 | Should   | US-24               | Yes                            | No (AMB-28)                                            |
| FR-25 | Must     | US-25               | Yes                            | No (AMB-29)                                            |
| FR-26 | Should   | US-26               | Yes                            | No (AMB-14, 15)                                        |
| FR-27 | Could    | US-27               | Yes                            | **Unresolved** (AMB-30, blocking)                      |
| FR-28 | Could    | US-28               | Yes                            | No (AMB-31, 32)                                        |

**Totals:** all 28 FRs are represented by 36 user stories, and original priorities are unchanged. 2 FRs are fully specified (FR-11, FR-12), 25 are specified with open ambiguities, and 1 (FR-27) is unresolved.

**Requirements that cannot be fully specified without clarification**

1. **FR-27 (unresolved):** the refund of a Completed payment conflicts with §2.5. US-27 AC1, AC2 and AC4 are testable. AC3 is not, until AMB-30 is answered.
2. **FR-13 and FR-26:** the settlement file format and what proves success are not in the brief (AMB-14, AMB-15).
3. **FR-4 and FR-10:** top-up idempotency and missing-key behaviour are undefined (AMB-06, AMB-12).
4. **FR-15:** the AquaCo error-code list is missing (AMB-17). The unique-reference rule's scope is unclear (AMB-18). NetCo is optional and has no story.

---

## 4. Non-Functional Requirements

Non-functional requirements (NFRs) define the quality attributes and constraints that determine how a system should operate, rather than specifying the functionality it provides. For PayLink, they are particularly important because the system handles financial transactions, customer wallet balances, and integrations with multiple external billers.

The following six NFRs are based on the expected quality requirements specified in Section 3.3 of the PayLink Year Work Project - Student Brief.

| ID     | Quality Attribute | Non-Functional Requirement                                                                                                                                                                                                     | Measurement / Verification Method                                                                                                                                                                                                                               | Acceptance Target                                                                      |
| ------ | ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- |
| NFR-01 | Correctness       | The system shall prevent duplicate charges when the same payment request is submitted multiple times and shall prevent wallet balances from becoming negative when concurrent payment requests compete for insufficient funds. | Execute automated duplicate-request and concurrent-payment tests. Inspect payment records, ledger entries, and wallet balances to verify that duplicate requests do not produce additional charges and concurrent transactions do not overspend the wallet.     | Zero double charges and zero negative balances in the concurrency and duplicate tests. |
| NFR-02 | Performance       | The system shall sustain the processing of payment requests at the required throughput when communicating with the configured mock billers.                                                                                    | Execute a controlled load test against the mock billers. Measure the number of payments actually processed per second throughout the test and produce a load-test report.                                                                                       | 100 payments per second sustained for 1 minute against the mock billers.               |
| NFR-03 | Resilience        | The system shall isolate failures affecting an individual biller so that an outage or unavailability of one biller does not prevent payment processing through other available billers.                                        | Simulate an outage of one mock biller while submitting payment requests to that biller and to other available billers. Verify that the affected biller's failure does not interrupt payments to the other billers.                                              | A biller outage does not stop payments to other billers.                               |
| NFR-04 | Modifiability     | The system shall support the addition of new billers through the Biller Integration module and configuration without requiring modifications to existing modules.                                                              | Introduce a new mock biller using a new integration and its configuration. Inspect the source-code changes and version-control diff to verify that no other modules have been modified.                                                                         | Adding a biller touches only the Biller Integration module and configuration.          |
| NFR-05 | Auditability      | The system shall maintain an audit record for every money movement, including the identity of who initiated or performed the movement, when it occurred, and why it occurred.                                                  | Execute scenarios involving different money movements, such as wallet top-ups, payment holds, completed charges, hold releases, refunds, and agent commissions. Inspect the resulting audit records and compare them against the corresponding money movements. | 100% of money movements have an audit record with who, when and why.                   |
| NFR-06 | Testability       | The system's domain logic shall be sufficiently covered by automated tests to allow its core business rules and transaction behaviour to be verified continuously through the CI pipeline.                                     | Run the automated test suite in GitHub Actions and inspect the generated line-coverage report for the domain logic.                                                                                                                                             | At least 70% line coverage on domain logic, measured in CI.                            |

### Verification Approach

The six NFRs will be verified during Phase 2 through automated tests, controlled scenarios, source-code inspection, and CI reports.

1. **Correctness (NFR-01):** Implement automated tests for the duplicate payment scenario and concurrent wallet transactions. The tests will verify that repeated requests with the same idempotency key return the original result and that simultaneous payments cannot cause the wallet balance to become negative. These tests correspond to hard cases 1 and 4 in Section 2.7.

2. **Performance (NFR-02):** Run a controlled load test against the mock billers, generating payment requests at the required rate. Measure the number of payments actually processed per second throughout the one-minute test and produce a report showing whether the required sustained throughput was achieved.

3. **Resilience (NFR-03):** Simulate an unavailable mock biller while keeping the other mock billers operational. Submit payments to both the unavailable biller and the available billers, then verify that payments to the available billers continue to be processed.

4. **Modifiability (NFR-04):** Add a new mock biller as a controlled change. Review the Git diff to confirm that the changes are restricted to the Biller Integration module and configuration, without modifications to existing modules.

5. **Auditability (NFR-05):** Run tests covering the different types of money movements supported by PayLink. Inspect the audit records and verify that every corresponding movement has the required information: who performed it, when it occurred, and why it occurred.

6. **Testability (NFR-06):** Configure the GitHub Actions pipeline to execute the automated tests and generate a line-coverage report. Verify that the domain logic meets the required coverage target.

These verification activities are planned for Phase 2. They describe how compliance will be demonstrated and do not imply that the requirements have already been implemented or achieved.

### Assumptions and Open Questions

The project brief establishes the six quality attributes and their acceptance targets. However, some implementation and verification details remain unspecified.

1. **Performance test scope:** The brief specifies 100 payments per second for one minute but does not define the expected response-time distribution, error-rate allowance, or precise meaning of a successfully processed payment for load-testing purposes. How should asynchronous payments, such as TopUpNet payments, be counted when measuring the required throughput?

2. **Performance environment:** The hardware resources, database configuration, and execution environment for the load test are not specified. The team should document the environment used so that the results can be interpreted consistently.

3. **Resilience behaviour:** The brief requires an outage affecting one biller not to stop payments to other billers, but does not specify the expected handling of requests directed to the unavailable biller beyond the existing timeout and Unknown payment-state rules. The team should clarify how this behaviour will be demonstrated.

4. **Audit record details:** The brief requires every money movement to have an audit record containing who, when, and why. It does not define the exact audit-record schema or how the actor should be represented for automatically initiated operations, such as scheduled retries and reconciliation.

5. **Domain logic coverage scope:** The brief requires at least 70% line coverage of domain logic but does not explicitly define which packages or classes are included in the domain logic coverage calculation. The team should agree on the scope before configuring the CI coverage report.

### Coverage Check

All six expected NFRs from Section 3.3 of the original PayLink project brief have been included.

| Expected Quality Attribute | Included ID | Original Acceptance Target Preserved |
| -------------------------- | ----------- | ------------------------------------ |
| Correctness                | NFR-01      | Yes                                  |
| Performance                | NFR-02      | Yes                                  |
| Resilience                 | NFR-03      | Yes                                  |
| Modifiability              | NFR-04      | Yes                                  |
| Auditability               | NFR-05      | Yes                                  |
| Testability                | NFR-06      | Yes                                  |

**Final review:**

- All six expected quality attributes are covered.
- Every NFR has an objectively verifiable acceptance target.
- All six original acceptance targets have been preserved without changing their numerical values or introducing additional guarantees.
- Verification methods are aligned with the project's mock billers, wallet and ledger functionality, modular architecture, automated testing, and GitHub Actions pipeline.
- No implementation achievements are claimed.
- Unspecified details have been identified as open questions rather than converted into invented requirements.

---

## 5. Requirement Priorities

Requirement prioritization identifies the importance assigned to each functional requirement in the original project brief. It helps the development team understand which requirements are classified as Must, Should, or Could while maintaining traceability between the original requirements and their corresponding user stories.

PayLink uses three priority classifications:

- **Must:** Requirements explicitly classified as Must in the project brief.
- **Should:** Requirements classified as Should in the project brief.
- **Could:** Requirements classified as Could in the project brief.

These classifications are copied directly from Section 3.2 of the PayLink Year Work Project - Student Brief. They represent the original requirement priorities and should not be interpreted as an implementation sequence or changed based on technical considerations.

### Functional Requirements Priority Table

| Functional Requirement | Description                                                                                                           | Original Priority | Corresponding User Stories         |
| ---------------------- | --------------------------------------------------------------------------------------------------------------------- | ----------------- | ---------------------------------- |
| FR-1                   | A customer can register and has a basic verification level.                                                           | Must              | US-01                              |
| FR-2                   | A customer can be upgraded to verified, which raises limits.                                                          | Should            | US-02                              |
| FR-3                   | A customer can view wallet balance (available and held) and transaction history.                                      | Must              | US-03                              |
| FR-4                   | A customer can top up the wallet (simulated card or agent cash).                                                      | Must              | US-04.1, US-04.2                   |
| FR-5                   | Every balance change creates a ledger entry; balances are computed from the ledger.                                   | Must              | US-05                              |
| FR-6                   | An admin can add, edit and disable billers and services.                                                              | Must              | US-06                              |
| FR-7                   | A customer can see the list of billers and the input fields each requires.                                            | Must              | US-07                              |
| FR-8                   | A customer can run a bill inquiry and see the amount, fee and total before paying.                                    | Must              | US-08                              |
| FR-9                   | A customer can pay a bill from the wallet.                                                                            | Must              | US-09                              |
| FR-10                  | A repeated request with the same idempotency key returns the original result.                                         | Must              | US-10                              |
| FR-11                  | A payment follows the life cycle in Section 2.5 and no other transitions.                                             | Must              | US-11                              |
| FR-12                  | Funds are held before the biller is called and released if the payment fails.                                         | Must              | US-12                              |
| FR-13                  | A payment that times out becomes Unknown and is re-queried by the retry rules.                                        | Must              | US-13.1, US-13.2                   |
| FR-14                  | The system accepts asynchronous callbacks from TopUpNet and ignores duplicates.                                       | Must              | US-14                              |
| FR-15                  | The system supports at least 3 billers with different formats (ElectroCo, AquaCo, TopUpNet); NetCo batch is optional. | Must              | US-15.1, US-15.2, US-15.3          |
| FR-16                  | Fees follow the rules in Section 2.6, including the promotion period.                                                 | Must              | US-16.1, US-16.2, US-16.3, US-16.4 |
| FR-17                  | An agent can pay on behalf of a customer and earns commission.                                                        | Should            | US-17                              |
| FR-18                  | Payments above the single-payment limit or the daily limit are rejected with a clear reason.                          | Must              | US-18.1, US-18.2                   |
| FR-19                  | More than 5 payments in 60 seconds blocks the account for 10 minutes.                                                 | Should            | US-19                              |
| FR-20                  | A support employee can search a payment by reference and see its full history.                                        | Must              | US-20                              |
| FR-21                  | A support employee can block and unblock an account.                                                                  | Should            | US-21                              |
| FR-22                  | A customer receives an SMS and a push message on completion and on failure.                                           | Must              | US-22                              |
| FR-23                  | Failed notifications are retried 3 times then marked undelivered.                                                     | Should            | US-23                              |
| FR-24                  | An admin can edit fee and limit values without redeploying.                                                           | Should            | US-24                              |
| FR-25                  | Every money movement and admin action is written to an audit log.                                                     | Must              | US-25                              |
| FR-26                  | The system produces a daily reconciliation report from a settlement file.                                             | Should            | US-26                              |
| FR-27                  | A customer can request a refund of a completed payment; support approves it.                                          | Could             | US-27                              |
| FR-28                  | An admin can view daily totals: payments, fees earned, commissions paid, failures per biller.                         | Could             | US-28                              |

### Priority Summary

The original project brief assigns the following priorities across the 28 functional requirements:

| Priority  | Number of Functional Requirements | Percentage |
| --------- | --------------------------------: | ---------: |
| Must      |                                19 |     67.86% |
| Should    |                                 7 |        25% |
| Could     |                                 2 |      7.14% |
| **Total** |                            **28** |   **100%** |

### User Story Priority Consistency

All 36 user stories in Section 3 were reviewed against the original priorities assigned to their parent functional requirements.

When a functional requirement is divided into multiple user stories, all related stories retain the same priority as the original requirement.

| Functional Requirement | Original Priority | Corresponding User Stories                                     | Priority Check |
| ---------------------- | ----------------- | -------------------------------------------------------------- | -------------- |
| FR-1                   | Must              | US-01 (Must)                                                   | Match          |
| FR-2                   | Should            | US-02 (Should)                                                 | Match          |
| FR-3                   | Must              | US-03 (Must)                                                   | Match          |
| FR-4                   | Must              | US-04.1 (Must), US-04.2 (Must)                                 | Match          |
| FR-5                   | Must              | US-05 (Must)                                                   | Match          |
| FR-6                   | Must              | US-06 (Must)                                                   | Match          |
| FR-7                   | Must              | US-07 (Must)                                                   | Match          |
| FR-8                   | Must              | US-08 (Must)                                                   | Match          |
| FR-9                   | Must              | US-09 (Must)                                                   | Match          |
| FR-10                  | Must              | US-10 (Must)                                                   | Match          |
| FR-11                  | Must              | US-11 (Must)                                                   | Match          |
| FR-12                  | Must              | US-12 (Must)                                                   | Match          |
| FR-13                  | Must              | US-13.1 (Must), US-13.2 (Must)                                 | Match          |
| FR-14                  | Must              | US-14 (Must)                                                   | Match          |
| FR-15                  | Must              | US-15.1 (Must), US-15.2 (Must), US-15.3 (Must)                 | Match          |
| FR-16                  | Must              | US-16.1 (Must), US-16.2 (Must), US-16.3 (Must), US-16.4 (Must) | Match          |
| FR-17                  | Should            | US-17 (Should)                                                 | Match          |
| FR-18                  | Must              | US-18.1 (Must), US-18.2 (Must)                                 | Match          |
| FR-19                  | Should            | US-19 (Should)                                                 | Match          |
| FR-20                  | Must              | US-20 (Must)                                                   | Match          |
| FR-21                  | Should            | US-21 (Should)                                                 | Match          |
| FR-22                  | Must              | US-22 (Must)                                                   | Match          |
| FR-23                  | Should            | US-23 (Should)                                                 | Match          |
| FR-24                  | Should            | US-24 (Should)                                                 | Match          |
| FR-25                  | Must              | US-25 (Must)                                                   | Match          |
| FR-26                  | Should            | US-26 (Should)                                                 | Match          |
| FR-27                  | Could             | US-27 (Could)                                                  | Match          |
| FR-28                  | Could             | US-28 (Could)                                                  | Match          |

### Special Attention: Requirements Divided into Multiple Stories

The following requirements were checked particularly carefully because they are represented by multiple user stories.

**FR-4 — Wallet Top-ups**

- Original priority: Must.
- US-04.1: Simulated card top-up — Must.
- US-04.2: Agent cash top-up — Must.

Both stories preserve the original priority.

**FR-13 — Unknown Payments and Reconciliation**

- Original priority: Must.
- US-13.1: Timeout handling and retry mechanism — Must.
- US-13.2: Resolving Unknown payments through settlement files — Must.

Both stories preserve the original priority.

**FR-15 — Biller Integrations**

- Original priority: Must.
- US-15.1: ElectroCo integration — Must.
- US-15.2: AquaCo integration — Must.
- US-15.3: TopUpNet integration — Must.

All three stories preserve the original priority. NetCo batch integration remains optional according to the original FR-15 description and does not have a separate user story.

**FR-16 — Fees and Commissions**

- Original priority: Must.
- US-16.1: Fixed fees for electricity and water — Must.
- US-16.2: Percentage fees for mobile top-ups — Must.
- US-16.3: Tiered fees for internet bills — Must.
- US-16.4: Promotional fee periods — Must.

All four stories preserve the original priority.

### Coverage and Consistency Check

- All 28 functional requirements (FR-1 to FR-28) are included.
- All original priorities are preserved.
- All 36 user stories have been checked against their parent functional requirements.
- Every user story has the correct priority.
- Divided requirements retain their parent priority.
- No functional requirement has been omitted.
- No unsupported priority has been introduced.
- Priority totals add up to 28.

**Final result:** 28 functional requirements reviewed, 36 user stories checked, and zero priority mismatches identified.

Section 5 covers functional requirement priorities only. The six NFRs in Section 4 remain without Must/Should/Could classifications, consistent with the original brief.

---

## 6. Questions, Ambiguities, and Decisions

Requirements analysis involves identifying missing information, ambiguous statements, and potential conflicts before implementation begins. This is particularly important for PayLink because misunderstandings about payment states, wallet balances, biller responses, or refunds could result in incorrect financial transactions.

This section distinguishes between decisions supported by the project brief or explicitly made during requirements analysis, questions that still require clarification, and conflicts that must be resolved before the affected functionality can be fully specified.

The original PayLink Year Work Project - Student Brief remains the authoritative source. Existing user stories and NFRs document how those requirements have been interpreted without silently changing their original meaning or priorities.

### 6.1 Decisions Made

The following decisions are supported directly by the project brief or were explicitly made while preparing the Requirements Pack.

| ID   | Topic                             | Decision                                                                                                                                                                                                        | Reason / Source                                                 |
| ---- | --------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------- |
| D-01 | Biller integrations               | ElectroCo, AquaCo, and TopUpNet are the three required billers. NetCo batch integration is optional.                                                                                                            | Original brief, FR-15                                           |
| D-02 | Payment lifecycle                 | Payments follow the transitions defined in the original payment lifecycle. Completed, Rejected, and Refunded are final states.                                                                                  | Original brief, Section 2.5                                     |
| D-03 | Unknown payments                  | An Unknown payment must not be refunded automatically. Funds remain held until the system establishes that the biller did not receive the payment.                                                              | Original brief, Sections 2.5–2.6                                |
| D-04 | Wallet and ledger                 | Every balance change must create a ledger entry. Wallet balances must be calculated from ledger entries rather than overwritten directly.                                                                       | Original brief, FR-5                                            |
| D-05 | Monetary calculations             | Money must use exact decimal types rather than floating-point arithmetic.                                                                                                                                       | Original brief, Section 2.6                                     |
| D-06 | Payment idempotency               | Repeating a payment request with the same idempotency key must return the original result without creating another charge.                                                                                      | Original brief, FR-10 and hard case 1                           |
| D-07 | Biller timeouts                   | Live billers have a 10-second timeout. A payment that receives no answer becomes Unknown.                                                                                                                       | Original brief, Section 2.6                                     |
| D-08 | Payment retries                   | Unknown payments are re-queried up to three times, after 1, 5, and 15 minutes, before waiting for reconciliation.                                                                                               | Original brief, Section 2.6                                     |
| D-09 | Fees and commissions              | The fee structures, promotion rules, and agent commission percentage specified in the brief are retained.                                                                                                       | Original brief, Section 2.6                                     |
| D-10 | Functional requirement priorities | All 28 functional requirements retain their original Must, Should, or Could classifications. Splitting an FR into multiple user stories does not change its priority.                                           | Original brief, Section 3.2 and Requirements Pack Section 5     |
| D-11 | NFR acceptance targets            | All six expected quality attributes and their original acceptance targets are retained. No Must/Should/Could classifications are assigned to NFRs.                                                              | Original brief, Section 3.3 and Requirements Pack Section 4     |
| D-12 | Duplicate top-ups                 | The proposed acceptance criterion requiring duplicate agent cash top-ups to be prevented was removed from US-04.2 because the brief does not define top-up idempotency. The behaviour remains an open question. | Revised US-04.2 and AMB-06                                      |
| D-13 | Missing idempotency key           | The proposed acceptance criterion requiring requests without an idempotency key to be refused was removed from US-10 because the brief does not specify this behaviour. The behaviour remains an open question. | Revised US-10 and AMB-12                                        |
| D-14 | Settlement confirmation           | US-13.2 distinguishes a settlement record showing successful payment from one that does not establish successful receipt. The precise evidence required remains unresolved.                                     | Revised US-13.2 and AMB-15                                      |
| D-15 | ElectroCo unique reference        | US-15.1 retains the unique-reference criterion because it is explicitly mentioned in the payment walkthrough. Its format, generation, and applicability to other billers remain unresolved.                     | Original brief, Section 2.2, step 6; revised US-15.1 and AMB-18 |

**Important:** D-12 through D-15 document decisions made while preparing the requirements documentation. They do not represent additional business rules confirmed by PayLink stakeholders. Removing an unsupported acceptance criterion does not mean that the underlying behaviour has been decided against.

### 6.2 Unresolved Questions

The existing Ambiguity Register (AMB-01 to AMB-32) contains the detailed findings from the user-story analysis. Rather than duplicating that entire register, this section highlights questions with significant implications for implementation, architecture, payment correctness, or testing.

| ID   | Related Requirement / Area              | Question or Ambiguity                                                                                                                                                                                                     | Why Clarification Is Needed                                                                                                                                 |
| ---- | --------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Q-01 | FR-4, US-04.2, AMB-04–06                | What are the rules for wallet top-ups regarding minimum and maximum amounts, fees, daily limits, and repeated requests?                                                                                                   | The brief defines payment limits and fees but does not clearly establish whether they also apply to wallet top-ups. Top-up idempotency is also unspecified. |
| Q-02 | FR-10, US-10, AMB-11–12                 | What should happen when a payment request has no idempotency key? What is the key's scope and retention period, and what happens if it is reused with a different request payload?                                        | These details affect duplicate prevention and payment-processing reliability.                                                                               |
| Q-03 | FR-13, US-13.1, AMB-13                  | Does the 10-second timeout apply to re-queries and asynchronous billers such as TopUpNet while waiting for callbacks?                                                                                                     | Different billers use different response mechanisms. Timeout behaviour must be clear to prevent incorrect payment-state transitions.                        |
| Q-04 | FR-13, FR-26, US-13.2, AMB-14–15        | What settlement-file formats and matching identifiers will be used? What information in a settlement record proves that a payment was successfully received?                                                              | Reconciliation resolves Unknown payments. Incorrect matching or interpretation could result in an incorrect completion or refund.                           |
| Q-05 | FR-14, US-14, AMB-16                    | How should asynchronous callbacks be authenticated, and how should the system handle conflicting callbacks, such as success followed by failure?                                                                          | Duplicate callbacks are covered by the brief, but callback authentication and conflicting responses are not fully specified.                                |
| Q-06 | FR-15, US-15.2, AMB-17                  | What are AquaCo's error codes and their corresponding customer-readable messages?                                                                                                                                         | The integration must translate AquaCo responses into meaningful payment outcomes and error messages.                                                        |
| Q-07 | FR-15, US-15.1, AMB-18                  | Is the unique biller reference required for every integration, and how should it relate to PayLink's idempotency key?                                                                                                     | The brief mentions a unique reference in the ElectroCo payment walkthrough but does not define its format or general applicability.                         |
| Q-08 | FR-16, FR-17, US-16.2, US-17, AMB-19–21 | What rounding rules should be applied to percentage fees and agent commissions? In an agent payment, whose wallet is debited and how is the customer identified?                                                          | These details affect financial calculations, ledger accuracy, and the correctness of agent transactions.                                                    |
| Q-09 | FR-19, US-19, AMB-23                    | Which payment attempts count towards the velocity rule? Does the 60-second period use a rolling window, and how is the sixth payment handled?                                                                             | The rule specifies more than five payments in 60 seconds but does not fully define the counting and window semantics.                                       |
| Q-10 | FR-21, US-21, AMB-25                    | Is a reason required when support blocks an account, and what happens to payments already in progress?                                                                                                                    | Account blocking could affect ongoing transactions and must be handled consistently with the payment lifecycle.                                             |
| Q-11 | FR-22, FR-23, US-22, US-23, AMB-26–27   | Which payment states trigger notifications, and does the three-retry notification rule mean three additional attempts or three attempts in total?                                                                         | Notification behaviour and retry counts need to be unambiguous for implementation and testing.                                                              |
| Q-12 | FR-24, US-24, AMB-28                    | Which configuration values can administrators modify, and how do configuration changes affect payments already in progress?                                                                                               | The brief requires fee and limit changes without redeployment but does not define the complete set of editable values or when changes take effect.          |
| Q-13 | FR-25, US-25, NFR-05, AMB-29            | What constitutes the required explanation of why a money movement occurred, and how should automatically initiated operations identify their actor?                                                                       | The auditability requirement requires who, when, and why for every money movement, but the exact audit-record structure is unspecified.                     |
| Q-14 | FR-27, US-27, AMB-30                    | Can a Completed payment be refunded even though Completed is defined as a final state and the lifecycle only permits Failed to transition to Refunded?                                                                    | The current requirements contain a lifecycle conflict that prevents the completed-payment refund flow from being fully specified.                           |
| Q-15 | FR-28, US-28, AMB-31–32                 | What exactly do daily payment totals and failures represent, and which time zone defines a day?                                                                                                                           | Reporting calculations could produce inconsistent results without agreed definitions and a consistent reporting period.                                     |
| Q-16 | NFR-02, Performance                     | How should a successfully processed payment be counted for the 100 payments per second target, particularly for asynchronous TopUpNet payments?                                                                           | The brief specifies throughput but does not define whether accepted, submitted, or finally confirmed payments count towards the target.                     |
| Q-17 | NFR-02, Performance                     | What hardware and execution environment should be used for the performance test?                                                                                                                                          | Test results depend on the environment. Documenting it is necessary for interpreting and reproducing results.                                               |
| Q-18 | NFR-03, Resilience                      | What should happen to payment requests directed to a biller that is currently unavailable, beyond the existing timeout and Unknown-state rules?                                                                           | The requirement establishes that other billers must continue operating but does not fully specify the affected biller's failure behaviour.                  |
| Q-19 | NFR-04, Modifiability                   | Does adding a biller through the integration module also require registering its metadata in the Biller Catalog, and how should that relate to the requirement that only the integration module and configuration change? | The architectural boundary between integration code and catalog configuration needs to be clear.                                                            |
| Q-20 | NFR-06, Testability                     | Which packages and classes constitute domain logic for the 70% line-coverage calculation?                                                                                                                                 | The CI coverage report needs a defined scope so that the acceptance target can be measured consistently.                                                    |

The NFR questions above concern how the original targets will be demonstrated; they do not change those targets. In particular, the performance target remains 100 payments per second sustained for one minute against mock billers, the resilience requirement remains that one biller's outage must not stop payments to other billers, and the modifiability, auditability, and testability targets remain as specified in Section 4. No additional numerical thresholds are proposed.

### 6.3 Conflicts and Inconsistencies

The following issues require particular attention. Some are direct conflicts in the requirements, while others are areas where the brief does not provide enough detail to establish a complete implementation or verification rule.

**C-01: Completed Payment Refund vs. Final Payment State**

**Status: Unresolved — Blocking**

The original payment lifecycle in Section 2.5 establishes that Completed, Rejected, and Refunded are final states. It also specifies that a Failed payment can transition to Refunded when its hold is released. However, FR-27 explicitly states that a customer can request a refund of a completed payment, subject to support approval.

No transition from Completed to Refunded is defined in the lifecycle.

**Affected requirements:** Original brief, Section 2.5 and FR-27; current Requirements Pack, US-11 and US-27; Ambiguity Register, AMB-30.

**Clarification required:** The instructor or stakeholder must determine whether:

1. A Completed payment is allowed to transition to Refunded as an additional lifecycle transition; or
2. A refund of a Completed payment is handled through a separate process without changing the original payment's final state.

**Current decision:** No decision has been made. US-27 AC3 remains explicitly unresolved. The team must not implement an assumed lifecycle transition before this issue is clarified.

**C-02: Unknown Payments and Eventual Resolution**

**Status: Requires clarification**

The original brief specifies that an Unknown payment remains held, is re-queried up to three times, and then waits for reconciliation. However, US-13.2 describes its objective as “No payment stays Unknown forever.”

The brief does not guarantee that every Unknown payment will eventually receive sufficient settlement information to determine its outcome. US-13.2 AC5 also allows a payment to remain Unknown and held while awaiting reconciliation.

**Affected requirements:** Original brief, Sections 2.5–2.6; current Requirements Pack, US-13.1, US-13.2 and US-26; Ambiguity Register, AMB-14 and AMB-15.

**Clarification required:** What should happen when reconciliation cannot establish whether a payment was received by the biller?

**Current decision:** The existing retry and reconciliation rules are retained. No guaranteed resolution deadline or additional state transition has been established. The wording of US-13.2 must not be interpreted as an additional guarantee beyond the original brief.

**C-03: Biller Addition and the Boundary of the Biller Catalog**

**Status: Requires clarification**

The modifiability NFR requires that adding a new biller touches only the Biller Integration module and configuration. The functional requirements also specify that administrators can add, edit, and disable billers and services (FR-6), and that customers can view available billers and their required input fields (FR-7).

The brief does not explicitly explain whether registering a new biller requires changes to the Biller Catalog module's code or can be handled through existing catalog functionality and configuration.

**Affected requirements:** Original brief, Sections 3.1–3.3; current Requirements Pack, FR-6, FR-7, FR-15 and NFR-04; Ambiguity Register, AMB-08.

**Clarification required:** Should a new biller be registered through existing Biller Catalog functionality and configuration, while only its protocol-specific implementation is added to Biller Integration?

**Current decision:** The original modifiability target is retained. No architectural exception or additional module modification has been approved.

**C-04: Settlement-Based Resolution and Evidence of Successful Payment**

**Status: Requires clarification**

The payment lifecycle allows an Unknown payment to become Completed when the biller later confirms payment through a callback, retry, or settlement file. However, the brief does not define exactly what constitutes successful confirmation in a settlement file.

US-13.2 distinguishes between a settlement record that shows successful payment and one that does not establish success, but the exact matching and confirmation rules remain unspecified.

**Affected requirements:** Original brief, Sections 2.5 and 2.7; current Requirements Pack, US-13.2 and US-26; Ambiguity Register, AMB-14 and AMB-15.

**Clarification required:** Which settlement fields must match before PayLink considers a payment successfully received? What should happen when a record exists but does not establish success?

**Current decision:** The existing settlement-based resolution approach is retained, but the exact matching and confirmation rules remain unresolved.

**C-05: Performance Measurement for Asynchronous Billers**

**Status: Requires clarification**

The performance NFR requires 100 payments per second sustained for one minute against mock billers. However, TopUpNet initially responds with “accepted” and provides the final success or failure result later through a callback.

The brief does not specify whether a payment counts towards the performance target when it is submitted, accepted by the biller, or finally completed.

**Affected requirements:** Original brief, Sections 2.4 and 3.3; current Requirements Pack, NFR-02 and its Verification Approach.

**Clarification required:** Which processing milestone defines a payment for throughput measurement, and how should asynchronous responses be accounted for?

**Current decision:** The original performance target remains unchanged. The measurement definition has not been finalized.

Overall, C-01 is the most significant conflict because it prevents the team from fully specifying FR-27 and the corresponding payment lifecycle behaviour. C-02 through C-05 are additional clarification areas that should be resolved before their affected implementation or verification decisions are finalized.

### 6.4 Final Review

| Verification Item                                                         | Result    |
| ------------------------------------------------------------------------- | --------- |
| Decisions are distinguished from unresolved questions                     | Confirmed |
| No unsupported decisions are presented as established facts               | Confirmed |
| Existing ambiguity register is referenced without unnecessary duplication | Confirmed |
| Payment lifecycle conflict involving FR-27 is documented                  | Confirmed |
| Duplicate payments, timeouts, callbacks, and reconciliation are reviewed  | Confirmed |
| Fees, commissions, and biller integrations are reviewed                   | Confirmed |
| NFR-related open questions are included                                   | Confirmed |
| Original functional requirement priorities are preserved                  | Confirmed |
| No additional functional or non-functional requirements are introduced    | Confirmed |
| Unresolved issues are explicitly identified                               | Confirmed |

**Final assessment:**

- The existing Ambiguity Register contains 32 identified ambiguities.
- This section consolidates the most important implementation and verification questions without duplicating the entire register.
- Five significant conflict or clarification areas have been highlighted.
- The FR-27 refund conflict remains unresolved and blocking.
- No original functional requirement priorities have been changed.
- No unsupported decisions have been introduced.

The Requirements Pack documents the current understanding of PayLink's requirements. However, the outstanding questions must be clarified before the affected functionality can be considered fully specified.

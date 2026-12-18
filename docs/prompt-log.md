# PayLink — Prompt Log

## Prompt Log Entry 1 — Functional Requirements: User Stories

- **Date:** 23 November 2026
- **Author:** Yassin
- **Stage:** Phase 1 — Requirements Engineering
- **Tool and model:** Claude — Sonnet 5.5

### Prompt 1 — Initial generation

**Prompt summary:** Asked Claude to act as a senior Business Analyst and Software Requirements Engineer and transform PayLink's FR-1 to FR-28 into at least 25 user stories.

The Prompt:

```text
Use this document as the authoritative source. (referring to the "PayLink Year Work Project - Student Brief" PDF)

Context / Role
Act as a senior Business Analyst and Software Requirements Engineer.
We are preparing the Phase 1 Requirements Pack for PayLink, a digital bill-payment and wallet backend system in Egypt.
Use the attached PayLink Year Work Project - Student Brief as the authoritative source for the system requirements.
Task
Transform the functional requirements in the project brief into a complete set of user stories with testable acceptance criteria.
Input
Carefully examine Section 3.2 (Functional Requirements), including FR-1 through FR-28, and any other relevant sections of the brief that provide necessary context.
Constraints

Produce at least 25 user stories.
Cover all 28 functional requirements (FR-1 through FR-28). Do not omit any requirement, including those marked Should or Could.
Preserve the original priority of every requirement: Must, Should, or Could.
Write each user story using this format:
As a [type of user], I want [capability], so that [benefit].
Every user story must have acceptance criteria written in Given / When / Then format.
Acceptance criteria must be specific, unambiguous, and testable.
Do not combine unrelated functional requirements into one vague user story.
Do not invent new business rules, features, or numerical values that are not supported by the project brief.
Use the other sections of the brief when necessary to make acceptance criteria precise, especially the payment lifecycle, wallet rules, fees, limits, and biller integrations.
If a requirement is unclear or missing information, explicitly flag it as an ambiguity instead of silently making an assumption.

Expected Output
Organize the response as follows:
3. Functional Requirements — User Stories
Create a numbered list or table containing:

Requirement ID (FR-1, FR-2, etc.).
User Story.
Priority (Must / Should / Could).
Acceptance Criteria (Given / When / Then).

Ensure every FR-1 through FR-28 is represented.
Coverage Check
At the end, provide a checklist mapping FR-1 through FR-28 to the generated user stories. Explicitly identify any requirement that could not be translated accurately due to missing information.
Do not generate the NFRs or other sections yet. Focus only on the functional requirements and their acceptance criteria.
```

### Initial AI response

Claude generated 36 user stories covering all 28 functional requirements, with acceptance criteria and an ambiguity register.

The first response was useful, but some acceptance criteria introduced behavior that was not explicitly supported by the brief. Examples included duplicate agent cash top-up handling and rejecting payment requests without an idempotency key. Some criteria also needed more precise wording, and the coverage check did not clearly distinguish between requirements represented by stories and requirements fully specified by the brief.

### Prompt 2 — Refinement

**Prompt summary:** Asked Claude to review and correct its initial output rather than generate a new set of stories.

The Prompt:

```text
We need to revise your previous PayLink user stories and acceptance criteria.
Your previous response was generally good, but a review against the original project brief identified several cases where you introduced behavior that the brief does not explicitly require or where your acceptance criteria were too absolute.
Please revise the previous response using the following corrections:

US-04.2, AC3:
You assumed duplicate agent cash top-ups must be credited only once. The brief explicitly requires idempotency for repeated payment requests, but does not explicitly define idempotency for top-ups. Do not present this as a confirmed requirement. Move it to the Ambiguity Register.
US-10, AC4:
You stated that a payment request without an idempotency key must be refused. The brief does not specify what happens when the key is missing. Remove this as a confirmed acceptance criterion and record it as an ambiguity.
US-02, AC2:
Do not guarantee that a payment is accepted merely because the customer has been upgraded. Other checks may still reject it. Rewrite the criterion so it verifies that the daily-limit restriction is satisfied after upgrading, without guaranteeing the overall payment outcome.
US-15.1, AC2:
Verify whether a unique biller reference is explicitly required by the project brief. If it is not explicitly required, remove it as a mandatory acceptance criterion or identify it as an implementation decision.
US-13.2, AC1:
Clarify that a settlement-file record must provide evidence of successful payment before an Unknown payment becomes Completed. Do not assume that the mere presence of a payment record always proves success.
Ambiguity Register:
Correct the numbering so that there are no unexplained missing IDs. Update every reference to an ambiguity in the user stories and coverage table accordingly.
Coverage Check:
Distinguish between requirements that are represented by user stories and requirements that are fully specified. FR-27 must remain explicitly unresolved because its refund behavior conflicts with the payment lifecycle in Section 2.5.

Additional instructions:

Preserve all 28 functional requirements.
Preserve their original Must/Should/Could priorities.
Keep at least 25 user stories.
Retain Given/When/Then acceptance criteria.
Do not invent new business rules or silently resolve ambiguities.
Preserve the existing useful content wherever it is correct.
Do not generate non-functional requirements yet.

Return the complete revised Functional Requirements section, including the user stories, Ambiguity Register and Coverage Check.
```

### Revised AI response

Claude returned a revised set of 36 user stories, preserving coverage of all 28 functional requirements.

The revised response:

- Removed the unsupported top-up idempotency and missing-key rejection criteria.
- Corrected the account-upgrade acceptance criterion.
- Clarified the settlement evidence needed to mark an Unknown payment as Completed.
- Renumbered the ambiguity register from AMB-01 to AMB-32.
- Separated story coverage from full specification.
- Kept FR-27 explicitly unresolved because its completed-payment refund requirement conflicts with the payment lifecycle defined in the brief.

### Verdict: Fixed

The first response was not accepted without review. We used a second, more specific prompt to correct unsupported assumptions and improve traceability to the original requirements.

The revised response is being used as the basis for the user-stories section, subject to our own review and corrections. We did not treat the AI-generated output as automatically correct.

## Prompt Log Entry 3 — Non-Functional Requirements

- **Date:** 23 November 2026
- **Author:** Yassin
- **Stage:** Phase 1 — Requirements Engineering
- **Tool and model:** ChatGPT — GPT-6

### Prompt

Asked ChatGPT to act as a senior Software Requirements Engineer and define PayLink's non-functional requirements using the original project brief as the authoritative source.

```text
Task: Define PayLink's Non-Functional Requirements (NFRs)
1. Role
Act as a senior Software Requirements Engineer with experience defining measurable non-functional requirements for financial and payment-processing systems.
2. Context
We are developing PayLink, a bill-payment and digital wallet backend system in Egypt.

Customers use PayLink to pay electricity, water, mobile and internet bills from their digital wallets. The platform integrates with multiple billers that use different protocols and response mechanisms.

The system must handle financial transactions reliably, prevent duplicate charges and negative balances, manage payment timeouts, and maintain accurate records of money movements.

I have attached the original PayLink project brief. Treat it as the primary source of truth.
3. Task
Prepare Section 4 of our Requirements Pack: Non-Functional Requirements (NFRs).

The project brief requires at least six measurable NFRs and provides six expected quality requirements with specific targets.

Use all six of the following:
1. Correctness: Zero double charges and zero negative balances in the concurrency and duplicate tests.
2. Performance: Sustain 100 payments per second for one minute against the mock billers.
3. Resilience: An outage affecting one biller must not stop payments to other billers.
4. Modifiability: Adding a new biller must require changes only to the Biller Integration module and configuration.
5. Auditability: 100% of money movements must have an audit record containing who, when and why.
6. Testability: At least 70% line coverage of domain logic, measured in CI.
4. Requirements and constraints
- Preserve the six targets exactly as stated in the project brief.
- Do not invent numerical targets, thresholds, or guarantees that the brief does not provide.
- Make each NFR specific, testable, and objectively verifiable.
- For requirements that are qualitative in the brief, define a clear pass/fail verification scenario without changing the original target.
- Distinguish the actual NFR from its verification method. Do not confuse a test procedure with the requirement itself.
- Explain what is being measured and how it can be demonstrated through tests, reports, or inspection.
- Keep the requirements appropriate for the Phase 1 design and requirements stage. Do not claim that we have already implemented or achieved these targets.
- Identify any missing details or assumptions that need clarification.
- Check consistency with the functional requirements and the system described in the brief.
- Do not add unrelated requirements just to increase the number.
5. Expected output
Produce a complete Markdown section that we can review and potentially add to /docs/requirements.md.

Use this structure:
4. Non-Functional Requirements
Briefly explain what NFRs describe and why they matter to PayLink.

Then provide a table with these columns:

| ID | Quality Attribute | Non-Functional Requirement | Measurement / Verification Method | Acceptance Target |

Include all six NFRs.

After the table, add:
Verification Approach
Briefly explain how each NFR can be verified during Phase 2 through automated tests, CI reports, or controlled scenarios.
Assumptions and Open Questions
List only genuine gaps or ambiguities that cannot be resolved from the project brief. Do not invent questions for information already provided.
Coverage Check
Confirm that all six expected NFRs from the brief are included and that their acceptance targets have been preserved.
6. Final review
Before presenting the answer, check:
- Are all six NFRs present?
- Does each have a measurable or objectively verifiable acceptance target?
- Have the original targets been preserved?
- Are the verification methods realistic for this project?
- Have any unsupported assumptions or invented thresholds been introduced?
Return the complete Markdown section, not a file and not a summary. Explain any important decisions briefly after the section.
```

### Summary of AI response

ChatGPT produced six NFRs with acceptance targets and verification methods. It also provided a verification approach, open questions and a coverage check.

All six expected quality attributes and their original acceptance targets were included. The response avoided inventing numerical thresholds for qualitative requirements such as resilience.

### Review and refinement

We reviewed the output against the original brief and identified additional clarification needed for performance measurement, particularly how asynchronous payments should be counted. We also refined the performance verification method to measure actual processed throughput rather than merely submitted requests.

### Verdict: Fixed

The initial response was substantially correct and retained as the basis of the NFR section. Minor clarifications were made to improve verification precision and identify unspecified implementation details.

## Prompt 4 — Questions, Ambiguities, and Decisions

- **Date:** 23 November 2026
- **Author:** Yassin
- **Stage:** Requirements Analysis — Questions, Ambiguities, and Decisions
- **Tool and model:** ChatGPT — GPT-6

### Prompt

```text
# Task: Document PayLink's Questions, Ambiguities, and Decisions

## 1. Role

Act as a senior Software Requirements Engineer experienced in identifying requirements ambiguities, documenting assumptions, and maintaining traceability in software requirements specifications.

## 2. Context

We are developing PayLink, a bill-payment and digital wallet backend system in Egypt.

I have attached the original PayLink Year Work Project - Student Brief. Treat it as the authoritative source.

Our Requirements Pack currently contains:

- Section 1: Problem Summary
- Section 2: Stakeholders
- Section 3: Functional Requirements expressed as 36 user stories covering FR-1 to FR-28
- Section 4: Six measurable Non-Functional Requirements
- Section 5: Requirement Priorities

I will also provide the current versions of these sections. Use them to understand what has already been documented and avoid repeating information unnecessarily.

## 3. Task

Prepare the final section of our Requirements Pack:

Section 6: Questions, Ambiguities, and Decisions

The project brief requires us to document questions asked by AI or ambiguities identified during requirements analysis, together with the decisions made.

Review the original brief and the existing Requirements Pack. Identify genuine ambiguities, missing details, conflicting statements, and assumptions that require clarification.

## 4. Requirements and Constraints

- Treat the original project brief as the primary source of truth.
- Check the existing user stories, NFRs, and priorities for ambiguities and inconsistencies.
- Do not invent answers or claim that a decision was made when it was not.
- Distinguish between:
  1. Decisions that have already been made.
  2. Unresolved questions requiring clarification.
  3. Conflicts or contradictions in the project brief or requirements.
- If an issue cannot be resolved using the brief, explicitly mark it as unresolved.
- Do not silently change functional requirements or their original priorities.
- Do not introduce new functional or non-functional requirements.
- Avoid repeating the complete ambiguity register already documented in Section 3. Reference the relevant FR, user story, or ambiguity ID where possible.
- Focus on ambiguities that could affect implementation, architecture, payment correctness, or testing.
- Include relevant open questions identified while defining the NFRs.
- Pay particular attention to the payment lifecycle, duplicate payments, timeouts, asynchronous callbacks, refunds, reconciliation, fees, commissions, and biller integration.
- Keep the section concise enough to be useful in a student requirements pack, but detailed enough to demonstrate proper requirements analysis.

## 5. Important Known Issue to Investigate

The project brief describes Completed, Rejected, and Refunded as final payment states. It also describes Failed payments as eligible for transition to Refunded after releasing the held funds.

However, FR-27 appears to describe a refund operation that may conflict with the stated payment lifecycle, particularly if a payment is already Completed.

Do not resolve this conflict by guessing. Explain the inconsistency, identify what needs clarification, and state whether a decision has actually been made.

## 6. Expected Output

Produce a complete Markdown section suitable for /docs/requirements.md.

Use this structure:

### 6. Questions, Ambiguities, and Decisions

Briefly explain why documenting ambiguities and decisions is important for PayLink.

#### 6.1 Decisions Made

Provide a table with:

| ID | Topic | Decision | Reason / Source |

Include only decisions that are genuinely supported by the brief or that we have explicitly agreed on in the existing Requirements Pack.

#### 6.2 Unresolved Questions

Provide a table with:

| ID | Related Requirement / Area | Question or Ambiguity | Why Clarification Is Needed |

Include genuine unresolved questions. Reference the relevant FR, user story, NFR, or ambiguity ID where possible.

#### 6.3 Conflicts and Inconsistencies

Identify any contradictions between the original brief and the current requirements documentation.

For each conflict, explain:
- What the conflicting statements are.
- Which requirements or sections are affected.
- What clarification is needed.

#### 6.4 Final Review

Confirm that:
- Decisions are distinguished from unresolved questions.
- No unsupported decisions have been presented as facts.
- Relevant ambiguities and conflicts have been documented.
- The section is consistent with the original brief and Sections 1–5.

## 7. Final Review Before Responding

Check the complete section against the original project brief and the supplied Requirements Pack.

Do not claim that all ambiguities are resolved if some remain open.

Return the complete Markdown section, not a file or a summary. Briefly explain any important findings after the section.
```

### Summary of answer

Produced Section 6 with 15 documented decisions, 20 prioritized clarification questions, and five major conflict or clarification areas. The response highlighted the unresolved FR-27 refund lifecycle conflict and retained the existing ambiguity register as the detailed reference.

### Verdict

**Accepted with revisions.** The structure and findings were useful and aligned with the project brief. The section was reviewed and refined to distinguish confirmed decisions from documentation decisions and unresolved business questions. FR-27 remains explicitly unresolved; no unsupported lifecycle transition was introduced.

---

## Prompt Log Entry 5 — Use Case Diagram

- **Date:** 24 November 2026
- **Author:** Nour Haithem
- **Stage:** Phase 1 — Design Pack
- **Tool and model:** Claude — Sonnet 5.5

### Prompt

```text
You are a Senior Software Architect and UML Designer.

We are building PayLink, a digital bill-payment and wallet backend system in Egypt.

I have attached the official "PayLink Year Work Project - Student Brief". Treat this document as the ONLY authoritative source for the system requirements.

TASK:
Create the UML Use Case Diagram for PayLink for Phase 1 of the project.

IMPORTANT:
Do not invent functionality that is not supported by the project brief.
Do not remove important actors or use cases.
Use the Functional Requirements FR-1 through FR-28 and the stakeholder information from the brief.

SYSTEM CONTEXT:
PayLink allows customers to pay electricity, water, mobile and internet bills using a digital wallet. Customers may interact directly with PayLink or through authorized agents. PayLink also integrates with external billers and supports administration, support, reconciliation and financial operations.

MAIN ACTORS TO CONSIDER:
- Customer
- Agent
- PayLink Administrator
- Customer Support Employee
- Finance / Reconciliation Team
- Biller
- External Biller Systems / Biller Integration
- Payment/Wallet system components only if they are truly external actors

TASK REQUIREMENTS:
1. Identify the correct external actors.
2. Identify the major system use cases derived from FR-1 through FR-28.
3. Group related use cases logically.
4. Show meaningful <<include>> and <<extend>> relationships only where they are justified.
5. Do not create relationships just to make the diagram complicated.
6. Keep the diagram readable and suitable for a university software engineering project.
7. Make sure the use cases represent the actual PayLink responsibilities, not internal implementation details.
8. Clearly distinguish actors outside PayLink from internal system functionality.

OUTPUT:
Return the complete PlantUML source code only.

Use:
@startuml
...
@enduml

After the PlantUML code, provide a short "Design Review" section explaining:
- actors identified
- major use cases
- important include/extend relationships
- any ambiguity in the brief that affected the diagram

Do not generate any other diagram.
```

### Summary of AI response

Generated a PlantUML use case diagram identifying the proposed external actors and the major PayLink use cases, with a short design review.

### Verdict: Accepted by the team

## The generated diagram was reviewed and accepted by the team for the Phase 1 Design Pack.

## Prompt Log Entry 6 — Domain Class Diagram

- **Date:** 24 November 2026
- **Author:** Nour Haithem
- **Stage:** Phase 1 — Design Pack
- **Tool and model:** ChatGPT — GPT-5.6

### Prompt

```text
You are a Senior Software Architect and UML Domain Modeling Expert.

We are designing PayLink, a digital bill-payment and wallet backend system in Egypt.

I have attached the official "PayLink Year Work Project - Student Brief". Treat it as the authoritative source.

TASK:
Create the UML Domain Class Diagram for PayLink.

The diagram must represent the important business/domain concepts described in the project brief and their relationships.

IMPORTANT:
This is a DOMAIN class diagram, not a database ER diagram and not a detailed implementation class diagram.

Do NOT include:
- Controllers
- REST endpoints
- DTOs
- Repositories
- Framework classes
- Database tables
- Technical infrastructure classes

Focus on business/domain concepts.

Consider the requirements and concepts in the brief, including:
- Customer
- Agent
- Wallet
- Wallet balance / held funds where appropriate
- Payment
- Bill
- Biller
- Service
- Payment states
- Fees
- Commission
- Transaction / money movement
- Refund
- Payment attempts or biller interaction where justified
- Settlement / reconciliation concepts where they are genuine domain concepts

For every class:
1. Choose a meaningful name.
2. Identify important attributes only.
3. Identify important domain relationships.
4. Add multiplicities where they can be derived from the requirements.
5. Do not invent attributes or relationships that are unsupported by the brief.

The Payment lifecycle is especially important:
Initiated -> FundsHeld -> SentToBiller -> Completed
Initiated -> Rejected
SentToBiller -> Failed
SentToBiller -> Unknown
Unknown -> Completed
Unknown -> Failed

Also consider the refund-related requirements, but DO NOT invent a Completed -> Refunded transition if the brief does not define it. Explicitly identify this as an unresolved requirement conflict if relevant.

OUTPUT:
Return:
1. Complete PlantUML source code.
2. A short explanation of the most important classes and relationships.
3. A list of assumptions or ambiguities that affected the model.

Use:
@startuml
...
@enduml

Keep the diagram readable and appropriate for a university software engineering project.

Do not generate a database ER diagram.
```

### Summary of AI response

Generated a PlantUML domain class diagram focused on PayLink's business concepts, relationships, and multiplicities, with explanations and noted assumptions.

### Verdict: Accepted by the team

## The generated diagram was reviewed and accepted by the team for the Phase 1 Design Pack.

## Prompt Log Entry 7 — Sequence Diagram: Pay a Bill

- **Date:** 24 November 2026
- **Author:** Nour Haithem
- **Stage:** Phase 1 — Design Pack
- **Tool and model:** Claude — Sonnet 5.5

### Prompt

```text
You are a Senior Software Architect and UML Sequence Diagram Expert.

We are designing PayLink, a digital bill-payment and wallet backend system in Egypt.

Use the attached official "PayLink Year Work Project - Student Brief" as the ONLY authoritative source.

TASK:
Create the UML Sequence Diagram for the "Pay a Bill" use case.

The sequence must show the important interactions from the moment a customer initiates a bill payment until the payment reaches the appropriate outcome.

MAIN SCENARIO:
A customer wants to pay a bill using their PayLink wallet.

The sequence should consider the relevant PayLink responsibilities, including where applicable:
- Customer
- PayLink API / application boundary
- Payment processing/domain logic
- Wallet
- Fee calculation
- Fraud/risk checks
- Payment lifecycle/state management
- Biller Integration
- External Biller
- Payment persistence / transaction record
- Notification component

The sequence must reflect the payment lifecycle defined in Section 2.5 of the brief.

Important lifecycle rules include:
- Initiated -> FundsHeld when fraud checks pass and the wallet has enough funds.
- Initiated -> Rejected when fraud checks fail or funds are insufficient.
- FundsHeld -> SentToBiller when the request is sent to the biller.
- SentToBiller -> Completed when the biller confirms.
- SentToBiller -> Failed when the biller refuses.
- SentToBiller -> Unknown when there is no answer within the timeout.
- Unknown may later become Completed or Failed based on a later biller response, retry or reconciliation.

Also respect the biller integration differences described in the brief.

IMPORTANT:
Do not invent API endpoints, database technologies, classes, or implementation details that are not required by the brief.

Show:
1. Successful payment flow.
2. Insufficient funds / rejected flow.
3. Biller rejection / failed flow.
4. Timeout / Unknown flow.
5. Later resolution of Unknown where appropriate.

Use UML alt/opt fragments where appropriate.

OUTPUT:
Return complete PlantUML source code only first.

Then provide a short design review explaining:
- main participants
- important interactions
- lifecycle transitions represented
- assumptions or ambiguities

Use:
@startuml
...
@enduml

Do not create any other diagram.
```

### Summary of AI response

Generated a PlantUML sequence diagram for the bill-payment flow, covering the main success and failure outcomes, timeout handling, and later resolution of Unknown payments.

### Verdict: Accepted by the team

## The generated diagram was reviewed and accepted by the team for the Phase 1 Design Pack.

## Prompt Log Entry 8 — Sequence Diagram: Refund a Failed Payment

- **Date:** 24 November 2026
- **Author:** Nour Haithem
- **Stage:** Phase 1 — Design Pack
- **Tool and model:** Claude — Sonnet 5.5

### Prompt

```text
You are a Senior Software Architect and UML Sequence Diagram Expert.

We are designing PayLink, a digital bill-payment and wallet backend system in Egypt.

Use the attached official "PayLink Year Work Project - Student Brief" as the ONLY authoritative source.

TASK:
Create the UML Sequence Diagram for:
"Refund a Failed Payment"

IMPORTANT:
Focus specifically on the failed-payment refund flow described by the project brief.

The brief defines that a payment can fail after being sent to the biller, and the held wallet funds can then be released/refunded according to the payment lifecycle.

Do NOT assume that a Completed payment can automatically transition to Refunded.

The project brief contains a possible conflict involving FR-27 and the payment lifecycle:
- Section 2.5 describes Completed, Rejected and Refunded as final states.
- FR-27 discusses requesting a refund of a completed payment.
- The exact lifecycle handling for that case is unresolved.

Therefore, DO NOT invent a solution for the Completed-payment refund conflict.

For this sequence diagram, model the clearly defined FAILED PAYMENT refund scenario.

Participants may include:
- Customer
- PayLink API / Application
- Payment Processing
- Payment State / Domain Logic
- Wallet
- Transaction / Persistence
- Biller Integration
- Biller
- Notification component

Show a realistic sequence such as:
1. Failed payment is identified.
2. The payment failure is recorded.
3. The system verifies that the payment is eligible for refund/release.
4. Held funds are released back to the customer's available wallet balance.
5. The payment state becomes Refunded where supported by the brief.
6. The transaction/audit record is updated.
7. The customer is notified.

Use alt/opt fragments for relevant failure conditions.

IMPORTANT:
- Do not invent unsupported business rules.
- Do not invent specific API endpoints.
- Do not invent database technology.
- Do not assume a refund is allowed for every failure unless supported by the brief.
- Keep the diagram focused on the business flow.

OUTPUT:
Return complete PlantUML source code.

After the code, provide:
1. Participants explanation.
2. Step-by-step explanation of the sequence.
3. Any ambiguity that must remain unresolved.
4. A short verification checklist against the project brief.

Use:
@startuml
...
@enduml
```

### Summary of AI response

Generated a PlantUML sequence diagram focused on releasing held funds after a failed payment, with participant and sequence explanations and an explicit note about the unresolved completed-payment refund conflict.

### Verdict: Accepted by the team

## The generated diagram was reviewed and accepted by the team for the Phase 1 Design Pack.

## Prompt Log Entry 9 — Payment State Diagram

- **Date:** 24 November 2026
- **Author:** Nour Haithem
- **Stage:** Phase 1 — Design Pack
- **Tool and model:** Claude — Sonnet 5.5

### Prompt

```text
You are a Senior Software Architect and UML State Machine Diagram Expert.

We are designing PayLink, a digital bill-payment and wallet backend system in Egypt.

Use the attached official "PayLink Year Work Project - Student Brief" as the ONLY authoritative source.

TASK:
Create the UML State Diagram for the PayLink Payment lifecycle defined in Section 2.5.

CRITICAL:
The payment lifecycle in the project brief is authoritative.

Every payment is in exactly one state.

The allowed transitions are:

1. Initiated
   -> FundsHeld
   Event: Fraud checks pass and wallet has enough funds

2. Initiated
   -> Rejected
   Event: Fraud check fails or funds are insufficient

3. FundsHeld
   -> SentToBiller
   Event: Request sent to biller

4. SentToBiller
   -> Completed
   Event: Biller confirms

5. SentToBiller
   -> Failed
   Event: Biller refuses

6. SentToBiller
   -> Unknown
   Event: No answer within timeout

7. Unknown
   -> Completed
   Event: Biller later confirms through callback, retry or settlement file

8. Unknown
   -> Failed
   Event: Biller later refuses, or reconciliation finds no payment

The brief also discusses Refunded as a final state associated with releasing held funds after a failed payment.

IMPORTANT:
Do not add arbitrary transitions.

Do not invent:
- Completed -> Refunded
- Rejected -> Refunded
- Failed -> Completed
- Unknown -> Refunded
unless the official brief explicitly supports them.

There is a known conflict involving FR-27 and refunding a completed payment. Keep this unresolved rather than inventing a transition.

TASK REQUIREMENTS:
1. Create a clean UML state machine.
2. Show every valid state.
3. Show every valid transition.
4. Label transitions with their events/conditions.
5. Make final states visually clear where appropriate.
6. Do not introduce unsupported transitions.
7. Preserve the exact meaning of the lifecycle from Section 2.5.

OUTPUT:
Return complete PlantUML code.

Then provide a transition validation table:

| From | Event/Condition | To | Supported by Brief? |

Finally provide:
- Any ambiguity related to Refunded.
- Any transition that must NOT be implemented because it is unsupported.

Use:
@startuml
...
@enduml
```

### Summary of AI response

Generated a PlantUML payment state machine and a transition validation table reflecting the lifecycle states and transitions supplied in the prompt.

### Verdict: Accepted by the team

## The generated diagram was reviewed and accepted by the team for the Phase 1 Design Pack.

## Prompt Log Entry 10 — Database ERD: Initial Attempt (Failed)

- **Date:** 24 November 2026
- **Author:** Nour Haithem
- **Stage:** Phase 1 — Design Pack
- **Tool and model:** ChatGPT — GPT-5.6

### Initial prompt

```text
You are a Senior Database Architect and Data Modeling Expert.

We are designing PayLink, a digital bill-payment and wallet backend system in Egypt.

Use the attached official "PayLink Year Work Project - Student Brief" as the ONLY authoritative source.

TASK:
Create the Entity-Relationship Diagram (ERD) for the PayLink database.

IMPORTANT:
This is a DATABASE ER DIAGRAM.

Do NOT create a UML domain class diagram.

The ERD should represent the persistent data required to support the PayLink requirements, including:
- Customers
- Agents
- Wallets
- Bills
- Billers
- Services
- Payments
- Payment state/status
- Fees
- Commissions
- Money movements / wallet transactions
- Payment attempts or biller interactions where justified
- Refund information
- Audit records
- Settlement/reconciliation information where required by the brief

For each entity:
- Define a clear primary key.
- Define important attributes.
- Define foreign keys.
- Define relationships.
- Define cardinalities.
- Avoid redundant data where possible.
- Keep the design normalized and suitable for a relational database.

IMPORTANT BUSINESS RULES TO REFLECT:
1. Wallet balances must distinguish available funds and held funds where required.
2. Payments must have a lifecycle/state.
3. Duplicate payment requests must be handled according to the idempotency requirement in the brief.
4. Money movements must be auditable.
5. Biller and service information must support multiple billers.
6. Different biller integrations may have different protocols and response mechanisms.
7. Unknown payments may later be resolved through callback, retry or reconciliation.
8. Settlement/reconciliation data must support investigation of payment outcomes.
9. Fees and agent commissions must be traceable.

Do not invent:
- Specific database technology.
- Unnecessary tables.
- Unsupported fields.
- Unsupported business rules.

If the brief does not define a specific attribute or relationship, clearly mark it as an implementation decision or assumption rather than presenting it as a mandatory requirement.

OUTPUT:
Return:
1. Complete ERD source code using Mermaid ER diagram syntax.
2. A short explanation of every major entity.
3. A relationship/cardinality explanation.
4. Important assumptions and ambiguities.
5. A traceability check showing how the ERD supports the major functional requirements.

Use:

erDiagram
...

Keep the ERD readable and suitable for a university software engineering project.
```

### Initial AI response and identified problem

The initial response generated a Mermaid ERD whose relationship section included numerous entities and relationships, such as CUSTOMER, WALLET, AGENT, BILLER, SERVICE, BILL, PAYMENT, PAYMENT_ATTEMPT, FEE, COMMISSION, LEDGER_ENTRY, REFUND, AUDIT_RECORD, NOTIFICATION, SETTLEMENT_FILE, SETTLEMENT_RECORD, RECONCILIATION_REPORT, and RECONCILIATION_DIFFERENCE.

The output did not sufficiently meet the expected ERD requirements. The relationship list alone expanded into a large set of tables, and the resulting design was not considered a sufficiently controlled, compact, and fully validated relational schema for the project.

### Verdict: Rejected

The first ERD attempt was not accepted. A more specific prompt was prepared to constrain the table count, require complete PlantUML entity definitions and attributes, and demand validation of keys, cardinalities, normalization, financial integrity, and requirements traceability.

### Relationship code generated by the failed prompt

The following relationship section was included in the generated output:

```plantuml
' =========================
' RELATIONSHIPS
' =========================

CUSTOMER ||--|| WALLET : owns

AGENT ||--o| WALLET : receives_commission_in

BILLER ||--o{ SERVICE : provides

SERVICE ||--o{ BILL : has

CUSTOMER ||--o{ PAYMENT : makes

AGENT ||--o{ PAYMENT : performs_for

BILL ||--o{ PAYMENT : paid_by

PAYMENT ||--o{ PAYMENT_ATTEMPT : has

PAYMENT ||--o| FEE : has

PAYMENT ||--o| COMMISSION : generates

AGENT ||--o{ COMMISSION : earns

WALLET ||--o{ COMMISSION : receives

WALLET ||--o{ LEDGER_ENTRY : contains

PAYMENT |o--o{ LEDGER_ENTRY : causes

PAYMENT ||--o| REFUND : has

WALLET ||--o{ REFUND : receives

PAYMENT |o--o{ AUDIT_RECORD : audited_by

PAYMENT ||--o{ NOTIFICATION : generates

BILLER ||--o{ SETTLEMENT_FILE : sends

SETTLEMENT_FILE ||--o{ SETTLEMENT_RECORD : contains

SETTLEMENT_FILE ||--o| RECONCILIATION_REPORT : produces

RECONCILIATION_REPORT ||--o{ RECONCILIATION_DIFFERENCE : identifies

PAYMENT |o--o{ RECONCILIATION_DIFFERENCE : may_appear_in

SETTLEMENT_RECORD |o--o{ RECONCILIATION_DIFFERENCE : may_cause

@enduml
```

## Prompt Log Entry 11 — Database ERD: Corrected PlantUML Prompt

- **Date:** 24 November 2026
- **Author:** Yassin
- **Stage:** Phase 1 — Design Pack
- **Tool and model:** ChatGPT — GPT-6

### Corrected prompt

```text
Task: Design PayLink's Complete Database ERD in PlantUML

1. Role

Act as a senior Database Architect and Software Engineer with strong experience in relational database design, financial transaction systems, digital wallets, and payment-processing platforms.

Your task is to design a complete, technically sound Entity-Relationship Diagram (ERD) for PayLink, based on the project documents I provide.

Do not produce a superficial diagram. I need a proper database design that could realistically serve as the foundation for implementing the PayLink backend.

2. Project Context

We are developing PayLink, an Egyptian bill-payment and digital wallet backend system.

The system allows customers to pay electricity, water, mobile, and internet bills using their digital wallets. Authorized agents can also make payments on behalf of customers.

The system integrates with multiple external billers that use different communication protocols and response mechanisms.

The database must support:

- Customer and agent accounts.
- Wallet balances and financial transactions.
- Bill payments and their complete lifecycle.
- Multiple billers and their different integration methods.
- Payment attempts, retries, and delayed responses.
- Fee calculation and promotional rules.
- Agent commissions.
- Notifications.
- Reconciliation and auditability where supported by the requirements.

3. Source Documents and Priority

I will provide:

1. The original PayLink Year Work Project - Student Brief.
2. Our current Requirements Pack ("requirements.md").

Read both documents before designing anything.

Use the original project brief as the authoritative source. Use the Requirements Pack to understand how the team has translated the brief into functional requirements, user stories, NFRs, decisions, and unresolved questions.

Important:

- Do not invent business rules that are not supported by the documents.
- Do not silently resolve ambiguities or conflicts in the Requirements Pack.
- If a database design decision depends on an unresolved question, explicitly identify the assumption.
- Distinguish between requirements, necessary technical design decisions, and optional implementation choices.

4. ERD Scope and Table Count

Design an ERD containing 10–12 tables ideally, with an absolute maximum of 13 tables.

I want a reasonably compact design, but do not sacrifice database correctness just to reduce the table count.

Avoid:

- Creating unnecessary tables for every small concept.
- Splitting entities without a genuine relational or normalization reason.
- Adding unrelated entities that are not needed by PayLink.
- Creating generic tables that make the design difficult to understand.
- Overcomplicating the database with speculative Phase 2 functionality.

At the same time, do not combine unrelated entities into one table merely to stay under the limit.

Choose the entities based on the actual requirements, not simply to reach a particular number of tables.

5. Database Design Requirements

The ERD must be a genuine relational database design, not merely a conceptual diagram.

A. Entities and Attributes

For every table, define:

- Table name.
- Every necessary column.
- Primary key (PK).
- Foreign keys (FK).
- Appropriate data types.
- Whether each column is nullable or NOT NULL.
- Unique constraints where necessary.
- Important CHECK constraints where appropriate.

Use sensible, consistent naming conventions.

Avoid vague attributes such as "data", "details", or "information" when more specific columns are appropriate.

B. Relationships and Cardinality

Every relationship must be explicitly represented.

Show:

- One-to-one relationships.
- One-to-many relationships.
- Many-to-many relationships, using junction tables where necessary.
- Optional versus mandatory relationships.
- Foreign-key ownership.

Use correct crow's-foot cardinality notation.

Do not create relationships simply because two tables have similar names. Every relationship must have a real business or referential-integrity justification.

C. Normalization

Design the schema using appropriate relational database normalization, generally targeting Third Normal Form (3NF).

Ensure:

- No unnecessary duplicated data.
- No repeating groups.
- No attributes that depend on only part of a composite key.
- No transitive dependencies where they can reasonably be avoided.
- Historical transaction records retain the information needed to understand what happened at the time.

Do not over-normalize to the point where the schema becomes unnecessarily complicated.

D. Financial Data Integrity

This is particularly important because PayLink handles customer money.

The design must correctly represent:

- Available wallet balance.
- Held wallet funds.
- Wallet balance movements.
- Payment amounts.
- Fees.
- Agent commissions.
- Refunds or released holds where applicable.

Use exact decimal types for EGP amounts. Never use FLOAT or DOUBLE for financial values.

Ensure that the schema can support:

- Preventing negative wallet balances during concurrent payments.
- Preventing duplicate payment processing through idempotency.
- Recording every financial movement.
- Keeping funds held while a payment has an Unknown status.
- Releasing held funds when a payment is confirmed Failed.
- Avoiding automatic refunds while the payment outcome is Unknown.

Explain how the database design supports these requirements. Do not assume that a simple "balance" column alone is sufficient.

E. Payment Lifecycle

The ERD must support the payment lifecycle specified in the project brief:

"Initiated → FundsHeld → SentToBiller → Completed / Failed / Unknown"

Additional transitions:

- "Initiated → Rejected"
- "Unknown → Completed / Failed"
- "Failed → Refunded"

Respect the fact that Completed, Rejected, and Refunded are final states under the stated lifecycle.

Do not invent additional payment statuses or transitions.

The design must support:

- Tracking payment status.
- Recording biller references.
- Tracking payment attempts and retries.
- Handling asynchronous biller responses.
- Handling duplicate callbacks safely.
- Supporting reconciliation of Unknown payments.

If you believe an additional table is needed for these capabilities, justify it.

F. Biller Integration

PayLink integrates with multiple billers using different protocols and response mechanisms.

The database should support the required biller information and configuration without unnecessarily coupling the database to individual biller implementations.

Consider:

- Biller identity.
- Biller type or supported service.
- Integration protocol or method.
- Relevant configuration.
- Biller-specific references.
- Different response and processing mechanisms.

Do not store sensitive credentials as ordinary plaintext database fields.

G. Fees, Promotions, and Commissions

The database must support the fee rules described in the brief:

- Electricity and water: fixed 2.50 EGP.
- Mobile: 1.5%, minimum 1 EGP.
- Internet: 2 EGP for bills up to 200 EGP, and 4 EGP above 200 EGP.
- Promotions can make fees zero for a selected biller during configured dates.
- Agents receive 40% of the fee when the payment is completed.

Represent these rules in a way that is maintainable and can accommodate different fee calculation methods.

Do not hardcode every fee rule as a separate table unless there is a genuine reason.

6. Important Design Constraints

- Target 10–12 tables; never exceed 13.
- Use a relational database design suitable for a backend application.
- Use meaningful primary and foreign keys.
- Avoid unnecessary composite keys.
- Add indexes and unique constraints where they are justified.
- Clearly distinguish between current account data and historical transaction data.
- Do not use JSON as a substitute for properly modeled relational data.
- Do not create a separate table for every payment status.
- Do not add frontend/UI entities.
- Do not add speculative microservice-specific database structures.
- Keep the design appropriate for the Phase 1 modular monolith.

7. Required Output

I want the following deliverables, in this exact order.

Part 1 — Design Overview

Briefly explain:

- The database design approach.
- The total number of tables.
- The purpose of the main groups of tables.
- Any important assumptions made because of unresolved requirements.

Part 2 — Entity Inventory

Provide a table containing:

Table| Purpose| Primary Key| Important Foreign Keys

Include every entity in the proposed ERD.

Part 3 — Complete PlantUML ERD Source Code

This is the most important deliverable.

Generate the complete, compilable PlantUML source code for the entire ERD.

Requirements:

- Use PlantUML's entity-relationship notation.
- Use "entity" blocks.
- Show every column and its data type.
- Explicitly mark PKs, FKs, and unique keys.
- Show all relationships using correct cardinality notation.
- Include meaningful relationship labels.
- Keep the diagram organized and readable.
- Group related entities visually if possible.
- Do not omit attributes to make the diagram shorter.
- Do not replace the actual ERD with a simplified illustration.

The code must be ready to save directly as:

"docs/design/database-er.puml"

Use valid PlantUML syntax. Do not provide pseudocode or Mermaid syntax.

Part 4 — Relationship Explanation

Explain every relationship in the diagram, including:

- Which table owns the foreign key.
- Why the relationship exists.
- Its cardinality.
- Whether the relationship is optional or mandatory.

Part 5 — Constraints and Indexes

List the important:

- Primary keys.
- Foreign keys.
- Unique constraints.
- CHECK constraints.
- Indexes.

Pay particular attention to idempotency keys, payment references, wallet transactions, biller callback identifiers, and other fields where duplicates could cause financial inconsistencies.

Part 6 — Requirements Traceability

Create a table mapping the important database design decisions to the relevant PayLink requirements or business rules.

Do not invent requirement IDs. Use the actual IDs from the Requirements Pack where applicable.

Part 7 — Design Validation

Perform a critical review of your own ERD.

Check specifically:

1. Are all foreign keys valid and connected to the correct tables?
2. Are all cardinalities correct?
3. Does the design avoid unnecessary duplication?
4. Can the database support the complete payment lifecycle?
5. Can it prevent duplicate payment processing?
6. Can it represent available and held wallet funds correctly?
7. Can it record every financial movement?
8. Can it support retries and asynchronous biller callbacks?
9. Can it support fee rules, promotions, and agent commissions?
10. Can it support reconciliation?
11. Does it stay within the 13-table maximum?
12. Is the PlantUML code syntactically valid?

If you find a problem, fix the ERD before presenting the final version.

8. Quality Standard

I do not want a generic ERD that could belong to any bill-payment application.

I want a database design specifically tailored to PayLink's actual requirements.

Prioritize:

1. Correctness.
2. Referential integrity.
3. Financial consistency.
4. Proper normalization.
5. Coverage of the project requirements.
6. Simplicity and maintainability.

Do not start generating the PlantUML code immediately. First analyze the source documents, identify the necessary entities and relationships, validate the proposed schema, and then generate the final complete code.

If a requirement cannot be represented confidently because the source documents contain an ambiguity, identify it rather than inventing a solution.
```

### Summary of AI response

The corrected prompt was used to request a compact but complete PlantUML ERD, targeting 10–12 tables and imposing an absolute maximum of 13. It required explicit entity attributes and data types, PKs, FKs, nullability, constraints, relationship cardinalities, financial integrity support, payment lifecycle coverage, and requirements traceability.

### Verdict

Accepted as the corrected ERD-generation prompt. The generated ERD must still be reviewed by the team against the original brief and Requirements Pack before being treated as final. The prompt's table-count target must not override correctness or normalization, and unresolved requirements must remain explicitly identified.

## Prompt Log Entry 12 — Payment State Diagram: Incorrect AI Response

- **Date:** 24 November 2026
- **Author:** Nour Haithem
- **Stage:** Phase 1 — Design Pack
- **Tool and model:** ChatGPT — GPT-5.6

### Prompt — Initial attempt

```text
You are a Senior Software Architect and UML State Machine Diagram Expert.

We are designing PayLink, a digital bill-payment and wallet backend system in Egypt.

Use the attached official "PayLink Year Work Project - Student Brief" as the ONLY authoritative source.

TASK:
Create the UML State Diagram for the PayLink Payment lifecycle defined in Section 2.5.

CRITICAL:
The payment lifecycle in the project brief is authoritative.

Every payment is in exactly one state.

The allowed transitions are:

1. Initiated
   -> FundsHeld
   Event: Fraud checks pass and wallet has enough funds

2. Initiated
   -> Rejected
   Event: Fraud check fails or funds are insufficient

3. FundsHeld
   -> SentToBiller
   Event: Request sent to biller

4. SentToBiller
   -> Completed
   Event: Biller confirms

5. SentToBiller
   -> Failed
   Event: Biller refuses

6. SentToBiller
   -> Unknown
   Event: No answer within timeout

7. Unknown
   -> Completed
   Event: Biller later confirms through callback, retry or settlement file

8. Unknown
   -> Failed
   Event: Biller later refuses, or reconciliation finds no payment

The brief also discusses Refunded as a final state associated with releasing held funds after a failed payment.

IMPORTANT:
Do not add arbitrary transitions.

Do not invent:
- Completed -> Refunded
- Rejected -> Refunded
- Failed -> Completed
- Unknown -> Refunded
unless the official brief explicitly supports them.

There is a known conflict involving FR-27 and refunding a completed payment. Keep this unresolved rather than inventing a transition.

TASK REQUIREMENTS:
1. Create a clean UML state machine.
2. Show every valid state.
3. Show every valid transition.
4. Label transitions with their events/conditions.
5. Make final states visually clear where appropriate.
6. Do not introduce unsupported transitions.
7. Preserve the exact meaning of the lifecycle from Section 2.5.

OUTPUT:
Return complete PlantUML code.

Then provide a transition validation table:

| From | Event/Condition | To | Supported by Brief? |

Finally provide:
- Any ambiguity related to Refunded.
- Any transition that must NOT be implemented because it is unsupported.

Use:
@startuml
...
@enduml
```

### Initial AI response — Generated code

Despite being asked for a UML State Diagram, the AI returned a **sequence diagram** titled "PayLink - Refund a Failed Payment". The response introduced actors and participants such as Customer, PayLink API, Payment Processing, Wallet, Persistence, Biller Integration, Biller, and Notification, and used sequence-diagram messages and `alt` / `opt` fragments.

The generated PlantUML source is preserved below as evidence of the incorrect response:

```plantuml
@startuml
title PayLink - Refund a Failed Payment

actor Customer

participant "PayLink API / Application" as API
participant "Payment Processing" as PP
participant "Payment State / Domain Logic" as State
participant "Wallet" as Wallet
participant "Transaction / Persistence" as DB
participant "Biller Integration" as BI
participant "Biller" as Biller
participant "Notification" as Notify

== Payment failure ==

Biller -> BI : Refuse payment
BI -> PP : Payment failed

PP -> State : Transition SentToBiller -> Failed
State --> PP : Failed

PP -> DB : Record payment failure
DB --> PP : Failure recorded

== Failed payment refund / release ==

PP -> State : Verify payment is Failed
State --> PP : Failed

PP -> Wallet : Release held funds
Wallet -> Wallet : Move held balance\nback to available balance
Wallet -> DB : Create ledger entry\nfor released funds
DB --> Wallet : Ledger entry recorded
Wallet --> PP : Funds released

opt Refund state is supported by the agreed lifecycle
    PP -> State : Mark payment as Refunded
    State --> PP : Refunded
end

PP -> DB : Update transaction / audit record
DB --> PP : Record updated

PP -> Notify : Send failure/refund notification
Notify -> Customer : Payment failed and\nfunds released/refunded

== Alternative failure conditions ==

alt Payment is not eligible for refund/release
    PP -> DB : Record that no refund/release\nwas performed
    PP -> Notify : Notify customer of failure
    Notify -> Customer : Payment failed
else Refund/release succeeds
    PP -> DB : Confirm refund/release in history
    PP -> Notify : Notify customer
    Notify -> Customer : Funds returned to wallet
end

note right of State
Section 2.5 explicitly defines:
SentToBiller -> Failed
when the biller refuses.

The brief does NOT define:
Completed -> Refunded

Therefore this sequence does not
model a completed-payment refund.
end note

note right of Wallet
FR-12 requires held funds to be
released if the payment fails.

The brief defines Refund as:
"Returning held or charged money
to the wallet after a failed or
cancelled payment."

Every balance change creates
a ledger entry.
end note

@enduml
```

### Identified problem

The response did not satisfy the requested diagram type. It generated a sequence diagram for refunding a failed payment instead of a state machine showing payment states and transitions. It also did not provide the requested transition validation table.

### Verdict: Rejected

The generated response was rejected as an answer to the Payment State Diagram task because it was the wrong UML diagram type. Its content should not be treated as the required payment state diagram. The state diagram must instead show the lifecycle states and permitted transitions from Section 2.5, while keeping the FR-27 completed-payment refund conflict unresolved.

## Prompt Log Entry 13 — Biller Catalog REST API, Validation, and SQL Persistence

### Prompt

Implement the Biller Catalog module using TDD: REST endpoints (`POST /api/v1/billers`, `GET /api/v1/billers`, `POST /api/v1/billers/{code}/disable`), amount-limit and required-field validation, thread-safe in-memory store for tests, JPA/SQL persistence over the V1 catalog tables, and `BillerCatalogService` for Payments.

### Summary of AI response

Generated failing tests before each implementation commit:

- REST endpoints: test `643582a`, code `c276c1d`
- HTTP-level validation (`0 <= minAmount <= maxAmount`, non-blank required fields): test `5487816`, code `bd582f5`
- Thread safety in `BillerCatalog`: test `e5724da`, code `eef67a7`
- SQL persistence (`JpaBillerStore`): test `760cd0a`, code `d60a1ae`
- `BillerCatalogService`: test `cd56191`, code `96084ab`

### Verdict: Accepted with review

The team verified the REST status codes (`201`, `200`, `204`, `400`, `404`, `409`) and SQL round-tripping in `JpaBillerStoreTest`. Because the initial REST contract did not include biller name, protocol, or processing mode, `JpaBillerStore` applies documented defaults pending confirmation from the Payments owner.

## Prompt Log Entry 14 — Adapter and Factory Patterns for Biller Integration

### Prompt

Apply the Adapter and Factory patterns to isolate biller-specific protocols behind `BillerGateway`. Implement `BillerAdapter`, `BillerAdapterFactory`, and adapters for ElectroCo (v1/v2), AquaCo, and TopUpNet, returning `UNKNOWN` on timeout without retrying payment submission.

### Summary of AI response

Designed `BillerAdapter` extending `BillerGateway` with `billerCode()`, and `BillerAdapterFactory` accepting a `List<BillerAdapter>` indexed into a map (throwing `IllegalArgumentException` for unknown codes and `IllegalStateException` on duplicate codes). Kept the factory free of `@Component` initially until concrete adapters existed so Spring startup would not fail.

### Verdict: Accepted with review

Using a `List<BillerAdapter>` instead of `if/else` supports adding new billers (hard case 8) without modifying existing factory logic. Timeout handling intentionally returns `UNKNOWN` rather than `FAILED` (hard case 2) so held funds are not prematurely released and customers are not double-charged.

## Prompt Log Entry 15 — Callback Hardening, JDBC Persistence, and Ownership Tokens

### Prompt

Harden the TopUpNet asynchronous callback endpoint (hard case 6) by signing every field with HMAC-SHA256, preventing duplicate processing across restarts using plain JDBC (migration `V4`), and reserving events before invoking Payments. Update the reservation mechanism with a unique ownership token after PR review.

### Summary of AI response

- Hardening & field tampering tests: `6c6a23d` / `e7409b0` / `6b8e352`
- Callback endpoint & signing: `ff0fce2` / `6b5e47e` / `d890d48`
- Plain JDBC store (`V4__processed_callback_events.sql`): used `INSERT` on primary key `(biller_code, event_id)` instead of JPA `save()` so concurrent duplicates cannot turn into an update.
- Review fix (`f1dc895`): `tryReserve()` returns `Optional<String>` containing a UUID token; `markProcessed()` and `release()` require the matching token while status is `PROCESSING`, and stale takeover issues a new token.

### Verdict: Accepted after review fix

During PR #25 review, a concurrency bug was identified where an expired Worker A could mutate Worker B's reservation. Adding `reservation_token` and tests proving Worker A cannot mark or release a taken-over reservation resolved the issue.

## Prompt Log Entry 16 — Settlement Reconciliation and Discrepancy Persistence

### Prompt

Implement settlement file reconciliation (hard case 7): CSV parser rejecting malformed lines, importer reconciling valid lines, upload endpoint, database persistence of discrepancies (migration `V3`), and a read-only `PaymentStatusLookup` over the `payments` table.

### Summary of AI response

Delivered in TDD pairs:

- Reconciliation logic: test `80c350f`, code `330168b`
- CSV parser: test `22c638f`, code `fda2a40`
- Importer: test `0b20771`, code `aa042d2`
- Upload endpoint: test `d9c3b31`, code `093da06`
- Discrepancy persistence (`V3__reconciliation_discrepancies.sql`): test `7943869`, code `9cfb3bd`
- `JdbcPaymentStatusLookup`: read-only `SELECT current_status FROM payments WHERE payment_reference = ?`, replacing the temporary stub in `SettlementConfig`.

### Verdict: Accepted with review

Note for follow-up: `Rejected` and `Initiated` currently map to `OTHER` in `PaymentStatusLookup`; verify whether the reconciler should treat a settled `Rejected` payment as a discrepancy.

## Prompt Log Entry 17 — Notifications, RabbitMQ Consumer, and Coverage Gate

### Prompt

Implement retry backoff for SMS, email, and push notifications (hard case 5), consume payment events from RabbitMQ as a plain map, and configure JaCoCo to enforce 70% line coverage in CI.

### Summary of AI response

- Backoff & sender wiring: `2977025`/`c5bc588`, `c292407`/`c3d865f`, `d4f994e`/`57675b2`
- RabbitMQ consumer: `a3f0cb6`/`8374a5c`, `18460e3`, fix `377fcb2`
- JaCoCo 70% coverage gate: `7767334`

### Verdict: Accepted by the team

All tests pass in CI (`./mvnw clean verify`) with line coverage well above 70% (91.6% under gate rules; `wallet` and `accounts` at 77%).

---

# Phase 2 — Additional AI-Assisted Development Entries

> **Record-keeping note:** The following entries document real Phase 2 work discussed and reviewed during development. Where the original Copilot Agent prompt was not retained verbatim, the prompt is labelled as a reconstructed summary rather than an exact transcript. The verdicts distinguish implemented corrections from review findings that still require a code change.

## Prompt Log Entry 18 — Payment Orchestration, Idempotency, and Wallet Reservation

- **Date:** December 2026 (exact session date not retained)
- **Author:** Yassin
- **Stage:** Phase 2 — Payment Processing
- **Tool:** GitHub Copilot Agent in VS Code (model/version not recorded)
- **Record type:** Reconstructed prompt summary; not a verbatim transcript.

### Prompt summary

Asked the coding agent to implement the Payments module's payment-creation and orchestration flow using the existing project architecture and requirements. The work covered request validation, biller/catalog lookup, fee quotation, idempotency, wallet reservation, payment lifecycle updates, calling the biller adapter, and handling the returned payment outcome. The agent was instructed to keep biller network calls outside the wallet-reservation database transaction and to use public module APIs rather than reaching into other modules' repositories.

### Review and corrections

The implementation was reviewed against the payment lifecycle and financial-integrity requirements. The resulting flow reserves funds before contacting the biller and performs the external biller call after the reservation transaction has committed. Repeated requests with the same idempotency key return the existing payment result; a different request using the same key is rejected. An uncertain biller result retains the wallet hold rather than releasing funds prematurely.

The implementation was verified at the time with the Maven verification suite. Later recovery work added handling for payments left in intermediate states.

### Verdict: Accepted with implementation follow-up

The orchestration was retained. Recovery behavior and lifecycle edge cases were addressed in subsequent work rather than treating the initial implementation as complete.

## Prompt Log Entry 19 — Recovery of Interrupted Payment Processing

- **Date:** December 2026 (exact session date not retained)
- **Author:** Yassin
- **Stage:** Phase 2 — Payment Recovery
- **Tool:** GitHub Copilot Agent in VS Code (model/version not recorded)
- **Record type:** Reconstructed prompt summary; not a verbatim transcript.

### Prompt summary

Asked the coding agent to make payment processing recoverable when execution is interrupted after payment creation or while a biller request may already have been sent. The key constraint was that a retry must not submit a second biller payment when the first request may have succeeded or may still be processing.

### Review and corrections

The recovery behavior was refined so that an `Initiated` payment can resume the reservation path safely, while a payment already in `SentToBiller` is not blindly resubmitted. If the outcome cannot be established safely, the payment is treated as `Unknown` and its funds remain held for later status resolution/reconciliation.

This avoids interpreting a network timeout or process interruption as proof that the biller did not receive the request. The conservative handling was preferred over an automatic resubmission that could create a duplicate charge.

### Verification

The focused recovery tests and the full Maven verification suite passed at the recorded checkpoint: 310 tests, with zero failures or errors. Subsequent lifecycle work expanded the test suite.

### Verdict: Fixed and accepted

The initial retry behavior was not allowed to resubmit an uncertain biller payment. The recovery path was revised and covered by tests.

## Prompt Log Entry 20 — Fraud Checks and Chain of Responsibility

- **Date:** December 2026 (exact session date not retained)
- **Author:** Yassin
- **Stage:** Phase 2 — Fraud Checks and Design Patterns
- **Tool:** GitHub Copilot Agent in VS Code (model/version not recorded)
- **Record type:** Reconstructed prompt summary; not a verbatim transcript.

### Prompt summary

Asked the coding agent to implement fraud/risk checks as a Chain of Responsibility and integrate them into payment processing before wallet funds are reserved. The implementation covered single-payment amount limits, daily limits by account verification level, and velocity-based blocking.

### Review and corrections

The implementation was checked against the ambiguity register. The requirements still contain unresolved interpretation questions concerning whether the daily limit includes fees, the exact velocity-window/count semantics, and the day-boundary/time-zone rule. Those points were not to be silently presented as settled business decisions.

The implementation therefore documents the policy and fails closed when required policy decisions are not configured, rather than pretending that an unapproved interpretation is authoritative. The policy details and open questions are recorded in `docs/fraud-policy.md` and the requirements/ambiguity documentation.

### Verification

The coding agent reported that the full Maven verification suite passed at that checkpoint: 321 tests, with zero failures or errors, and `git diff --check` clean.

### Verdict: Accepted with explicit unresolved assumptions

The Chain of Responsibility structure was retained. Ambiguous business semantics were not treated as confirmed requirements; they remain subject to team/instructor clarification.

## Prompt Log Entry 21 — Payment Lifecycle History and Unknown-Status Re-query

- **Date:** December 2026 (exact session date not retained)
- **Author:** Yassin
- **Stage:** Phase 2 — Lifecycle Hardening
- **Tool:** GitHub Copilot Agent in VS Code (model/version not recorded)
- **Record type:** Reconstructed prompt summary; not a verbatim transcript.

### Prompt summary

Asked the coding agent to harden payment lifecycle persistence and recovery using the existing database schema. The work included recording each payment state transition with its timestamp and cause, ensuring payment-state and wallet changes remain transactionally consistent, preventing duplicate releases, and re-querying biller status for `Unknown` payments without resubmitting the original payment.

### Review and corrections

The implementation was revised to write lifecycle history in the same transaction as the corresponding state change. Failed outcomes release held funds idempotently, and duplicate outcome handling must not release the same hold twice. Unknown-payment recovery uses the existing read-only biller status APIs and a bounded number of status checks; it does not create another payment submission.

The implementation used the existing schema rather than adding migrations. The recorded re-query schedule interprets the brief's 1-, 5-, and 15-minute intervals as waits between checks; that interpretation should remain documented because the brief does not explicitly define whether those are offsets from the time the payment becomes Unknown or delays between successive checks.

### Verification

The final verification checkpoint reported 328 tests, zero failures, zero errors, and zero skipped tests. `git diff --check` was also clean.

### Verdict: Accepted with a documented timing assumption

Lifecycle history and idempotent failed-payment release were implemented and tested. The re-query timing interpretation remains an assumption rather than a confirmed clarification of the brief.

## Prompt Log Entry 22 — Independent Review of Unknown-Payment Re-query Failure Windows

- **Date:** 18 December 2026
- **Author:** Yassin
- **Stage:** Phase 2 — Code Review / Reliability Review
- **Tool:** ChatGPT — GPT-6 (review of Copilot-generated implementation)
- **Record type:** Review summary; not a verbatim prompt transcript.

### Prompt summary

Asked for a findings-only review of the payment result handler, payment store, Unknown-payment re-query service, wallet operations, related tests, requirements, schema, and ADR 0006. The review was specifically asked to examine transaction boundaries, wallet idempotency, retry behavior, concurrency, and module ownership.

### Findings and corrections required

The review found two concrete failure windows:

1. **A status-check attempt can consume retry budget without a biller query being made.** The implementation records a pending status-check attempt before calling the read-only biller status endpoint. If the process stops after committing that attempt but before making the request, the pending attempt is counted toward the three-check limit. Repeated crashes could therefore exhaust the budget without actually querying the biller.
2. **A confirmed outcome can leave a pending status-check attempt behind.** The payment outcome can be committed by the result handler before the status-check attempt is marked complete. If execution stops between those operations, the payment may be final while the attempt remains pending. Conversely, if outcome handling fails, the pending attempt may remain and consume retry budget.

The review did **not** establish a duplicate wallet movement in the examined success/failure paths. Payment-state transitions are conditional, and wallet hold operations use locking and state checks. No changes were made during this findings-only review.

### Proposed correction

Separate an in-flight claim/lease from a completed status-check attempt, allow expired claims to be recovered, and make recording the biller response plus applying the payment outcome recoverable and idempotent. The biller status endpoint is read-only, so repeating a status query is safer than repeating a payment submission.

### Verdict: Findings accepted; implementation correction pending

These are genuine review findings, not completed fixes. They must not be described as resolved until the code is changed and the relevant tests pass. This entry records the review and the corrective action required.

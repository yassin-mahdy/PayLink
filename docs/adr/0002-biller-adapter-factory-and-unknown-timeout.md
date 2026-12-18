# ADR 0002: Adapter and Factory Patterns with UNKNOWN on Timeout

- **Status:** Accepted
- **Scope:** Biller Integration (Hard Cases 2 and 8)

## Context

PayLink integrates with multiple billers using different protocols and payload formats (ElectroCo v1/v2 REST/JSON, AquaCo XML/SOAP-style, TopUpNet async REST/JSON with callbacks). Live biller calls can also time out after 10 seconds without telling us whether the biller actually processed the charge.

## Decision

1. **Adapter pattern:** Define a single `BillerGateway` contract (`inquire`, `pay`, `checkPaymentStatus`) extended by `BillerAdapter` with `billerCode()`. Each biller has an isolated adapter that translates its protocol into the shared DTOs.
2. **Factory pattern:** `BillerAdapterFactory` accepts a `List<BillerAdapter>` and indexes them by `billerCode()`. Unknown or null codes throw `IllegalArgumentException`; duplicate codes fail fast with `IllegalStateException`.
3. **Timeout behavior:** If a live biller does not respond within 10 seconds, the adapter returns `UNKNOWN` (`TIMEOUT`) and does not retry `pay` itself.

## Consequences

- Adding a new biller requires implementing and registering a new `BillerAdapter` without modifying existing `if/else` routing logic.
- Returning `UNKNOWN` prevents prematurely releasing held funds and avoids double-charging the customer; follow-up status checks remain owned by Payments.

## Alternatives Considered

### Option 1: Provider-specific conditionals

Implement biller-specific behavior using `if/else` or `switch` statements inside a shared integration service.

- Advantages: Simple to start with and requires fewer classes.
- Disadvantages: Every new biller increases conditional complexity, couples provider-specific protocols to the shared service, and makes changes riskier.

### Option 2: Adapter and Factory patterns — Selected

Give each biller its own adapter behind a common interface, and use a factory to select the adapter by biller code.

- Advantages: Isolates provider-specific protocols, makes adding billers easier, and keeps the payment orchestration independent of provider details.
- Disadvantages: Introduces additional interfaces and classes.

### Timeout handling alternatives

Automatically retrying a timed-out payment could submit the same payment twice if the biller processed the original request but its response was lost. The selected approach returns `UNKNOWN` and avoids automatically resubmitting the payment. The system can subsequently use the biller's status inquiry mechanism to resolve the outcome.

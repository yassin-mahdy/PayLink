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

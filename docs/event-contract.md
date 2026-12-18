# Payment event contract (Payments to Notifications)

Payments publishes one JSON message per payment change. Notifications reads it.

| Item | Value |
|---|---|
| Exchange | `paylink.events` (topic) |
| Routing keys | `payment.completed`, `payment.failed`, `payment.unknown` |
| Queue read by Notifications | `paylink.notifications`, bound to `payment.*` |

## Fields

| Field | Required | Meaning |
|---|---|---|
| `eventId` | yes | Unique id. A repeated delivery has the same id. |
| `eventType` | yes | `PaymentCompleted`, `PaymentFailed` or `PaymentUnknown` |
| `occurredAt` | yes | UTC time of the change |
| `paymentReference` | yes | The payment's reference |
| `customerId` | yes | Number. Used to find the customer's contact details |
| `billerCode` | no | Biller of the payment |
| `amount` | for `PaymentCompleted` | Decimal number, EGP |
| `reason` | no | For `PaymentFailed`: the reason shown to the customer |

Notifications ignores fields it does not know and event types it does not handle. A message it cannot
read is dropped (not retried). A failed SMS, email or push never affects the payment.

## Open points for Payments and Accounts

1. Accounts holds no phone number, email or device token yet. Accounts should implement
   `RecipientDirectory`. Until then no message is sent.
2. Notifications remembers handled `eventId`s in memory only. A repeated event after a restart can send a
   second message.

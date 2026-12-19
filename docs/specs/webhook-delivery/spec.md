# Webhook Delivery Specification

## Purpose

Wire webhooks into the rule engine as a `SEND_WEBHOOK` action: build a JSON payload from the matched notification, POST it, classify failures (network / server / client), retry via WorkManager per a 3-way policy, and persist undelivered attempts to a failed-delivery queue. Rows still waiting on connectivity or permission are drained by automatic sweeps on app start and on a validated network change; permanently failed rows are re-sent only by a manual retry.

## Requirements

### Requirement: Webhook fires on rule match
The system SHALL POST a JSON payload to the configured webhook's URL (with its headers and auth applied) when a matched rule has an enabled `SEND_WEBHOOK` action, using the payload built per the rule's configured payload mode.

#### Scenario: Rule with webhook action sends a real POST
- GIVEN a rule with an enabled `SEND_WEBHOOK` action pointing at a reachable webhook
- WHEN a notification matches the rule
- THEN the system sends an HTTP POST to the webhook's URL with the built payload, headers, and auth applied

### Requirement: Failure classification
The system SHALL classify a delivery failure into exactly one of three categories: network (the target could not be reached from here), server (5xx response, or a timeout after connecting) or client (4xx response). Each category SHALL drive a distinct retry policy. Network versus server for I/O failures is decided by connection phase, not by exception type or message: a TLS handshake or peer-verification failure (`SSLHandshakeException`, `SSLPeerUnverifiedException`) is a client (config) error, never retried automatically; any other `SSLException` follows the rules below. A failure before a connection is established (DNS failure, no route, connection refused, connect timeout) is network; after a connection is established, a socket timeout is server and any other I/O failure is network.

#### Scenario: Connection failure classified as network
- GIVEN a webhook pointing at an unreachable host
- WHEN the delivery attempt fails to connect
- THEN the failure is classified as network

#### Scenario: Connect timeout classified as network
- GIVEN a webhook pointing at a private address that is not reachable from the current network
- WHEN the connection attempt times out before a connection is established
- THEN the failure is classified as network, not server

#### Scenario: HTTP 500 classified as server
- GIVEN a webhook endpoint that returns HTTP 500
- WHEN the delivery attempt completes
- THEN the failure is classified as server

#### Scenario: HTTP 401 classified as client
- GIVEN a webhook endpoint that returns HTTP 401
- WHEN the delivery attempt completes
- THEN the failure is classified as client

### Requirement: Network failure retry policy
When a delivery fails with a network classification, the system SHALL keep the delivery queued with failure type `NETWORK` and re-enqueue it with a fixed 15-minute delay under a `Constraints(NetworkType.CONNECTED)` constraint. There SHALL be no attempt cap, and a network failure SHALL NOT consume the server-retry budget (attempt count unchanged). The system SHALL NOT use WorkManager's exponential backoff for this path.

#### Scenario: Network failure retried every 15 minutes
- GIVEN a webhook delivery fails because the target is not reachable from here
- WHEN the failure is handled
- THEN the row is persisted with failure type `NETWORK` and its attempt count unchanged
- AND the delivery is re-enqueued with a 15-minute delay, repeating indefinitely while it stays unreachable

### Requirement: Immediate retry on network change
While the notification listener is connected, the system SHALL register a default-network callback and, when the default network reports the validated capability, trigger an automatic retry sweep immediately, ignoring triggers fewer than 30 seconds after the previous one (an unvalidated LAN-only network falls back to the 15-minute cadence). The automatic sweep SHALL re-enqueue only deliveries still waiting for connectivity or permission (failure type none, `NETWORK` or `LOCAL_NETWORK`), with no delay and the failure type reset. Rows classified as `SERVER` retain their scheduled delay; if scheduled work is missing, a sweep restores the remaining delay. Older unclassified rows with a server attempt count and timestamp receive the same treatment. Rows failed as `CLIENT` or with exhausted `SERVER` retries are re-sent only by manual retry. The sweep SHALL skip any row whose delivery attempt is running at that moment, and SHALL only reset an unchanged row, so a stale sweep cannot recreate or reclassify a resolved delivery. Automatic and manual sweeps use separate unique work names so one never replaces the other.

#### Scenario: Back on the home network
- GIVEN deliveries waiting on a LAN-only webhook while the device was away
- WHEN the device connects to a network
- THEN all waiting deliveries are re-attempted immediately instead of waiting for the next 15-minute slot

#### Scenario: Failed rows are not re-sent automatically
- GIVEN a delivery failed as `CLIENT` (or exhausted its `SERVER` retries)
- WHEN an automatic sweep runs
- THEN that delivery is not re-enqueued

#### Scenario: Running attempt is not replaced
- GIVEN a delivery whose attempt is running
- WHEN a sweep (automatic or manual) runs
- THEN that delivery is skipped

#### Scenario: Network flapping is debounced
- GIVEN a retry sweep was triggered by a network change
- WHEN another network becomes available less than 30 seconds later
- THEN no additional sweep is triggered

### Requirement: At-least-once delivery
Each delivery SHALL use unique work named `webhook_delivery_<deliveryId>`. Immediate re-enqueues (the sweep) replace any waiting attempt; a delayed re-enqueue made by a running attempt is appended so it never cancels itself. Delivery is at-least-once: a replace while a request is in flight may cause the same payload to be received twice.

### Requirement: Server failure retry policy
When a delivery fails with a server classification, the system SHALL persist the `SERVER` classification while waiting and retry with exponential backoff at 1 minute, 5 minutes, and 30 minutes — at most 3 retries after the initial attempt (4 attempts in total). If all retries are exhausted, the delivery SHALL be persisted to the failed-delivery queue.

#### Scenario: 5xx response retried with backoff
- GIVEN a webhook endpoint that returns HTTP 503
- WHEN the delivery is attempted
- THEN the system retries at approximately 1 minute, then 5 minutes, then 30 minutes after each failure
- AND after the third failed retry the delivery is persisted to the failed-delivery queue

#### Scenario: Timeout retried as server failure
- GIVEN a webhook endpoint that does not respond before the request times out
- WHEN the delivery is attempted
- THEN the failure is classified as server and follows the same backoff schedule as a 5xx response
- AND this applies to connect, read, and write timeouts alike (a socket timeout is never classified as network)

### Requirement: Client failure fails fast
When a delivery fails with a client classification, the system SHALL NOT retry. After the single failed attempt, the delivery SHALL be persisted to the failed-delivery queue marked as a config error, distinct from an unreachable/server status.

#### Scenario: 4xx response fails without retry
- GIVEN a webhook endpoint that returns HTTP 400
- WHEN the delivery is attempted
- THEN the system does not schedule a retry
- AND the delivery is persisted to the failed-delivery queue with a config-error status after the single attempt

### Requirement: Failed-delivery queue persistence
The system SHALL persist deliveries that exhaust retries or fail fast to a Room-backed failed-delivery table, storing enough data (webhook id, built payload, failure classification) to retry the exact same attempt later. The queue SHALL be unbounded for MVP — no max-size or max-age eviction.

#### Scenario: Exhausted server retry is queued
- GIVEN a webhook delivery that exhausts all 3 server-failure retries
- WHEN the final attempt fails
- THEN a row is persisted to the failed-delivery table with the webhook id, payload, and classification

#### Scenario: Queue accepts unbounded rows
- GIVEN the failed-delivery table already has many undelivered rows
- WHEN another delivery fails and is queued
- THEN the new row is persisted without any eviction of existing rows

### Requirement: Retry on app open
The system SHALL run an automatic retry sweep (rows with failure type none, `NETWORK` or `LOCAL_NETWORK`) when the app starts (`MyApplication.onCreate()`), through the same debouncer as network changes so the startup sweep and the listener's initial network callback collapse into one. A row that succeeds on retry SHALL be removed from the queue and update the owning webhook's `lastDeliveryStatus`/`lastDeliveryAt`. A row that fails again SHALL remain queued, reclassified per its new outcome.

#### Scenario: Queued item retried and delivered on app open
- GIVEN a failed-delivery row for a webhook that is now reachable
- WHEN the app is opened
- THEN the system retries the queued delivery
- AND on success the row is removed from the queue and the webhook's delivery status is updated to delivered

#### Scenario: Queued item still failing remains queued
- GIVEN a failed-delivery row for a webhook that is still unreachable
- WHEN the app is opened and the retry sweep runs
- THEN the delivery attempt fails again
- AND the row remains in the failed-delivery queue

### Requirement: Payload builder supports both modes
The system SHALL build the webhook payload from the matched notification and its extracted field values, using one of two modes selected on the action's config: a raw field checklist (each checked field emitted as a JSON key/value) or a custom JSON template whose `{{token}}` placeholders are substituted with built-in notification values or, as `{{field.<id>}}`, extracted field values resolved by field id (values are JSON-string-escaped). In field-checklist mode, selections reference fields by id, and extracted fields are emitted under a `fields` object keyed by each field's current name.

#### Scenario: Field-checklist payload includes only checked fields
- GIVEN a `SEND_WEBHOOK` action configured with field-checklist mode and two fields checked out of four extracted
- WHEN the payload is built
- THEN the JSON payload contains only the two checked fields

#### Scenario: Template payload substitutes tokens
- GIVEN a `SEND_WEBHOOK` action configured with a custom JSON template containing `{{field.<amountId>}}` and `{{field.<merchantId>}}`
- WHEN the payload is built from a match where those fields extracted `42.00` and `Acme`
- THEN the built payload has those tokens replaced with the extracted values

### Requirement: Local network access is checked before delivery
On Android 17+ the system SHALL check, before each delivery attempt, whether the webhook host resolves to a local-network address while the `ACCESS_LOCAL_NETWORK` permission is not granted. If so it MUST NOT send the request and MUST treat the attempt as a configuration error.

#### Scenario: Delivery to a LAN address without the permission fails fast
- GIVEN a webhook whose host resolves to a LAN address and the local-network permission is not granted
- WHEN a delivery is attempted
- THEN no HTTP request is sent
- AND the delivery is marked failed with failure type `LOCAL_NETWORK` and the webhook status becomes Config error
- AND it is not retried by WorkManager, but is re-sent by the automatic retry sweep (app start, validated network change) and by manual retry once the permission is granted

### Requirement: Sensitive payload data is never logged
The system MUST NOT write queued payload contents, webhook `authValue`, or other sensitive extracted field data to logs at any point — enqueue, retry attempt, success, or failure.

#### Scenario: Queued payload absent from logs
- GIVEN a delivery that fails and is persisted to the failed-delivery queue
- WHEN the failure is logged for diagnostics
- THEN the log output contains no occurrence of the payload body or the webhook's `authValue`

#### Scenario: Retry-sweep logs omit payload content
- GIVEN the app-open retry sweep processes a queued row
- WHEN the retry attempt is logged (success or failure)
- THEN the log output contains no occurrence of the queued payload body

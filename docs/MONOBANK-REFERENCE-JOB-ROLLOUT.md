# Monobank reference job rollout (candidate)

This is a compatibility stage, not a completed credential migration. Do not enable
reference writes in a mixed-version fleet. Existing BullMQ queue names, job IDs,
retry/retention policy and recovery discovery are deliberately unchanged to
preserve the global per-token limiter and restart behavior.

1. Deploy the compatible reader to **all** producers and workers with
   MONOBANK_REFERENCE_JOBS unset. Verify recovery and legacy jobs first.
2. Enable MONOBANK_REFERENCE_JOBS=true on producers and workers only after all workers can
   read both formats. For a single Compose instance, configure the backend
   environment explicitly and verify the effective container configuration.
3. Verify new job data has no apiToken field using a redacted field-presence
   check; never print full Redis job data. Verify same-token connections share
   the existing lane, restart recovery, and pending/active/failed counts.
4. Disable the flag to roll back writes if required. Keep compatible readers
   until all reference jobs are terminal and no retained jobs will be retried.
   Do not roll back to a pre-reader binary while reference jobs are outstanding.

The worker resolves credentials from the current encrypted connection, checks
account ownership, account type, external ID, provider, active connection, and
credential identity before using the existing limiter lane. It revalidates the
binding after HTTP. If a credential changes, the old job is rejected, not
executed under the new token. Automatic requeue of the exact date window on
rotation, durable failed-job remediation, status/completion races and
disconnect/rotation during database writes remain release blockers. Do not
enable the flag on production with real connections until these are resolved.

Legacy payloads and historical Redis snapshots may still contain plaintext.
After opt-in, active legacy jobs are rewritten in place to reference format before
provider calls, preserving queue name, ID, date range and retry state. The flag
must remain off during mixed-version deployment. Retained completed/failed jobs,
never-processed jobs and backup snapshots are not bulk rewritten or deleted. Inventory retained jobs,
drain safely, evaluate backup retention and rotate potentially exposed tokens
with the owner. Never copy raw payloads into logs or issue comments.

The client-info cache switches to a full HMAC in a separate versioned namespace.
Old cache keys expire normally (15-minute TTL); a cold cache can cause a
temporary extra request. All processes must share a stable application secret.
The queue's legacy truncated hash remains deliberately unchanged: a queue
namespace migration needs a shared limiter across versions, a drain strategy
and an inventory of pending jobs. No CodeQL dismissal is requested.

References:
- https://docs.bullmq.io/guide/going-to-production
- https://docs.bullmq.io/guide/rate-limiting
- https://docs.bullmq.io/guide/jobs/job-data
- https://api.monobank.ua/docs/index.html
- https://cheatsheetseries.owasp.org/cheatsheets/Secrets_Management_Cheat_Sheet.html

HTTP failures are classified locally and logged using only fixed operation names,
numeric status and locally constructed errors. Raw Axios errors, upstream bodies,
headers, paths and reflected error strings are not forwarded. Redirects are disabled
for the custom credential header. Review request tracing independently.

Queue inventory includes waiting (including paused), prioritized and delayed
jobs. A positive-priority job is not on the regular waiting list. Active group
status uses actual state queries rather than treating an asynchronous state
check as a boolean. These changes help drain verification; the counts remain
non-atomic observations while other workers are processing jobs.

BullMQ deduplication is scoped to a queue and ends when a retained job is
removed. A cross-queue handoff on rotation therefore needs durable idempotency
and an exact-window recovery record; simply copying a job ID into a new lane
is insufficient. See https://docs.bullmq.io/guide/jobs/job-ids and
https://docs.bullmq.io/guide/queues/auto-removal-of-jobs.

Connection creation now makes one fresh client-info request rather than two.
Credential refresh requires the same stored clientId, rejecting a different
bank customer or missing prior identity without updating the encrypted row.
Older connections without clientId require an explicit reconnect; no identity
is inferred from a replacement token. Pending-window recovery and concurrent
rotation/write fencing are still separate blockers.

# Member golden record service

Loads Veridian member and claims exports, merges them into one trusted record per member, and serves those records and a ranked call list to care-gap agents. Spring Boot 3, Spring Data JPA and one Postgres database.

**The main idea:** every accepted record is kept unchanged, and a golden record is a pure function of those records. The same records give the same result in any order, any number of times. Retries, late files, replays and rule changes all rely on that one property.

```
export files -> validate -> raw_events -> merge -> golden_members, member_gaps -> worklist_entries -> API
                   |                                                                    ^
                   +-> dead_letters                             contact_outcomes -------+
```

> **Lookup is `POST`, not `GET /members/{member_key}`.** The metadata calls `member_key` a member identifier, and identifiers must not appear in URLs. A key sent in a URL is refused with a message pointing to the right endpoint.

## Run it

**Without Docker:** run `LocalApplication` from your IDE (it is in `src/test/java`), or:

```bash
mvn spring-boot:test-run -Dspring-boot.run.main-class=com.memberrecord.LocalApplication
```

It starts its own Postgres on port 5433 (user `postgres`, any password) and needs no settings. Data is discarded when it stops.

**With Docker:** the compose file has a demo key for local use only.

```bash
docker compose up --build -d
```

Then load the sample data. Run it twice: the second run adds 0.

```bash
API_KEY=local-demo-key-amber-fields-01 scripts/load-sample-data.sh
```

```bash
KEY='X-API-Key: local-demo-key-amber-fields-01'
curl -H "$KEY" 'localhost:8080/v1/worklist?size=5'
curl -H "$KEY" --get localhost:8080/v1/members --data-urlencode 'care_manager=Brooks T.'
curl -H "$KEY" -H 'Content-Type: application/json' localhost:8080/v1/members/lookup \
     -d '{"member_key":"SYN-M-757701"}'
curl -H "$KEY" -H 'Content-Type: application/json' -H 'Idempotency-Key: call-0001' localhost:8080/v1/outcomes \
     -d '{"member_key":"SYN-M-757701","outcome":"reached","occurred_at":"2026-12-15T14:30:00Z"}'
```

- **Status page:** `http://localhost:8080/admin`, with any user name and the API key as the password
- **API docs:** `http://localhost:8080/swagger-ui.html`; choose Authorize and paste the key

**Tests:** `mvn verify` with Java 21. The API tests start a real Postgres themselves, so Docker is not needed.

**Deploy:** build the `Dockerfile` on any container host and set these variables.

| Variable | Example |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://host:5432/golden` |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | |
| `TENANT_KEYS` | `amber-fields=<random, 24+ characters>`; separate tenants with commas |
| `WORKLIST_AS_OF` | `2026-12-15`; leave empty to use today |
| `TODAY_LIST_ENABLED` | `false` switches off "Today's 20"; on by default |

Use `/healthz` for liveness and `/readyz` for readiness. The app listens on `PORT`, or 8080.

## API

| Endpoint | Purpose |
|---|---|
| `POST /v1/ingest/members`, `POST /v1/ingest/claims` | Load a file exactly as Veridian exports it |
| `POST /v1/members/lookup` | One golden record, with the evidence behind each gap |
| `GET /v1/members?care_manager=&page=&size=` | Search |
| `GET /v1/worklist?care_manager=&measure=&status=&page=&size=` | Ranked calls, with reasons. `status=needs_contact_info` or `needs_review` lists who needs fixing first |
| `GET /v1/worklist/today` | "Today's 20": the best members to call today. Can be switched off |
| `POST /v1/outcomes` | Save a call result. Needs an `Idempotency-Key` header |
| `POST /v1/ingest/dead-letters/replay` | Try rejected records again |
| `POST /v1/ingest/rebuild` | Recalculate every golden record from stored events |
| `GET /admin`, `GET /v1/admin/status` | Counts, rejects, data issues, recent runs |
| `GET /healthz`, `GET /readyz`, `GET /metrics` | Operations. `/metrics` needs a key |

Every error looks like `{"error":{"code","message","request_id"}}`.

## Code layout

| Package | Holds |
|---|---|
| `controller` | HTTP only: parameters, validation, status codes |
| `service` | Use cases and transactions |
| `service.feed`, `service.merge`, `service.worklist` | Plain rules: reading a feed, merging, deciding who to call |
| `repository`, `entity` | Spring Data JPA and the tables it maps |
| `dto` | Request and response bodies. Entities never leave the service layer |
| `domain` | Shared enums and immutable values |
| `config`, `security`, `exception`, `logging`, `util` | Supporting code |

**JPA by default, SQL where JPA cannot do the job.** Loading, saving and simple finders use Spring Data. Native queries are kept for: inserting a whole file with `ON CONFLICT` and reading back which rows were new, dead-letter upserts, the latest outcome per member (`DISTINCT ON`), worklist ranking with `NULLS FIRST`, and a few key lists and counts. Flyway owns the schema.

## Rules

**Idempotency.** An event is unique by tenant, source, feed, member, event date and content hash. The date matters: if a phone changes A, B, A, a hash of the content alone would drop the third record. Outcomes are unique by tenant and `Idempotency-Key`; reusing a key for a different call returns 409.

**Merge, by event time.**
- The newest `snapshot_date` wins. If two share a date, do-not-contact and deceased win.
- A blank never erases a known value.
- Members are linked only by `member_key`, never by name or phone. One key with two birth years goes to review and is not called.

**Closing gaps.** A `closes_gap` claim from the same year closes the gap unless a snapshot taken after the claim was received still lists it. In that case the conflict is flagged: COL-E and BCS-E stay closed, because a screening stays done, and CBP reopens, because blood pressure can change.

**Priority.** Safety rules run first and separately: do-not-contact, opted out, phone not allowed, deceased, no open gaps, identity in doubt, no usable phone, wrong number. Everyone left is scored:

| Factor | Points |
|---|---|
| Risk: Very High / High / Moderate / Low | 40 / 30 / 20 / 10 |
| Each open gap | 10 |
| Never contacted / over 30 days ago / 8 to 30 days ago | 20 / 15 / 10 |

Ties go to the oldest contact. The weights are in `application.yml`. A call never closes a gap; only a claim or a newer export does.

## Today's 20

`GET /v1/worklist/today` returns up to 20 members for the whole plan. It reads the existing worklist and adds points while reading. It stores nothing, so `/v1/worklist` and its scores do not change.

- **Year-end weighting:** when fewer than 30 days of the measure year are left, each open gap from that year is worth 10 more points. Nothing is added on 1 December (30 days left); it starts on 2 December and stops on 1 January.
- **Same safety rules:** only callable members appear. If fewer than 20 qualify, the list is shorter.
- **Already contacted today:** the member leaves the list and the next one moves up.
- **Switch:** set `TODAY_LIST_ENABLED=false` and restart. The endpoint then returns 404 `FEATURE_DISABLED`; everything else keeps working. The weight, window and size are under `golden-record.today-list`.

**What leadership should know:** all three measures end on 31 December, so in December every open gap gets the extra points. In practice the list favours members with several gaps. With the supplied data on 15 December, 7 of the 20 differ from the normal top 20: five Very High risk members with one gap drop out, and one Low risk member with three gaps comes in. Lower `year-end-per-gap` if that is too strong.

**Limit:** the points are added at read time, so Postgres sorts all callable members. That took about 0.3 s with 112,000 members on a small machine. For millions, store this score in its own indexed column.

## Data issues found

112 members and 8 claims were supplied. None had to be rejected.

| Issue | Count | Handling |
|---|---|---|
| Files are dated 2026-12-09, but the brief says 2026-12-15 | 5 files | The file date drives merging; the brief's date drives the worklist |
| Gaps listed as open that a later claim closes | 4 | Closed, with the claim as evidence |
| Do-not-contact members | 8 | Never listed, and their phone is not returned |
| ...of those, prefs that still allow phone or SMS | 5 | Do-not-contact wins; flagged |
| Phone missing (`N/A`, blank) or unusable (`5550100`, `(713) 555-01`, `000-000-0000`) | 2 + 3 | Member kept, phone cleared, moved to `needs_contact_info` |
| Last call was a wrong number | 18 | Not called until a different number arrives |
| Contact dated after the export (12-14 and 12-18) | 2 | Kept and flagged; never scored as "never contacted" |
| Contact times in mixed offsets (`Z`, `-05:00`, `-06:00`) | 24 not in UTC | Stored in UTC |
| Same full name, different birth year | 7 pairs | Kept as separate people |
| Phones shared by several members | 24 phones, 62 members | Not used for matching |

Result: **82 callable, 20 need contact info, 10 excluded.** Open gaps go from 170 to 166. `SampleDataIngestTest` checks these totals.

## Assumptions

- Veridian's gap flags are correct as of the file date. The service does not recalculate HEDIS rules.
- Each upload is a full record per member. A member missing from a file has not been deleted.
- A newer export may lift a do-not-contact flag. An opt-out given to an agent during a call stays until someone reviews it.
- The kickoff mentioned address as a field agents need. The export has none, so it is not returned.
- The score weights are a starting point for care managers to confirm.

## What I cut

- **Other feeds and cross-source matching** (CMS, Medicaid, lab, pharmacy). `member_key` is unique only within a source, so these need an identity link table first.
- **Pulling from Veridian's API.** Files are posted in; the documented host does not exist. A scheduled pull would respect 5 requests per second and `Retry-After`.
- **OAuth and row-level security.** API keys and tenant-scoped keys and queries are in place. I would add both before real data.
- **Cursor paging and a review screen.** Page numbers get slower deep into a very large list.

**Known limits:** each tenant has one writer at a time, using a lock on its `tenants` row. That keeps merging simple and is quick at this size. The merge trusts Veridian's dates, so a wrong but believable date can win.

## Where to change things

| Change | Place |
|---|---|
| New feed or renamed field | Edit the `FeedAdapter`, then replay dead letters. A second source also needs adapter selection by source and a source setting per tenant |
| Different ranking | Implement `WorklistPriorityPolicy`, or edit the weights; scores refresh at startup |
| Merge rule | `GoldenRecordMerger` or `CareGapResolver`, then call rebuild |
| Who may be called | `ContactEligibilityRules`, kept apart so ranking changes cannot affect safety |

## Scaling to 5M records per tenant

**Intake.** Uploads go to object storage, and the API returns a run ID at once. A splitter puts chunks of about 1,000 records on a queue such as SQS or Kafka, partitioned by tenant and hashed member key. One member's events then always reach the same worker, and that ordering replaces today's tenant-wide lock.

**Backpressure.** Workers pull only what they can finish. Each tenant has a limit on chunks in flight, so one large load cannot starve the others. When queue age passes a threshold, intake returns 429 with `Retry-After` and the Veridian puller slows down.

**Retries and DLQ.** Temporary errors retry with exponential backoff and jitter, five times. This is safe because event inserts are idempotent. A record that cannot be read goes straight to dead letters with a reason, as it does now. A chunk that keeps failing goes to a DLQ that raises an alert and can be replayed.

**Storage.** `raw_events` is partitioned by tenant and month and loaded with `COPY`. Only touched members are re-merged. Lookups and the worklist use read replicas, and worklist totals become cached counts.

**What Postgres gives up.** We get transactions, unique constraints and simple operations. We give up easy horizontal write scaling: past one primary we would shard by tenant, which makes cross-tenant queries harder. Large analytical scans also belong elsewhere, so raw history would be copied to a warehouse. Replicas lag slightly, so an agent's own outcome must be read from the primary.

**Watch.** Queue age, dead-letter rate, blank rate per field, and p95 lookup time.

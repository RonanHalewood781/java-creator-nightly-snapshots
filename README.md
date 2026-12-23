# Nightly learning-commerce snapshots in Java

The decision is simple: replace a machine-owned cron entry and a separate command-line storage credential with one small Java service that owns the schedule, snapshot boundary, and upload receipt. This example gathers a course creator's digital-asset deliveries, subscriber changes, and content-processing stages into one dated JSON object; Infrai supplies the storage boundary through a single `INFRAI_API_KEY`, and the integration remains plain REST with no SDK to install.

## Run the working path

The demo creates a uniquely named `creator-learning-demo-...` bucket, builds the teaching example for `teacher-ada`, requests a presigned PUT, and uploads the bytes to `creators/teacher-ada/<date>/nightly-snapshot.json`. Its `--once --cleanup` mode deletes the object and bucket in a `finally` block, lists objects to check object deletion, and verifies that listing after bucket deletion returns empty `items` (HTTP 404 is also accepted). Cleanup failures fail the command. If you set `SNAPSHOT_BUCKET` for this demo, use a dedicated empty bucket that the demo may delete.

```bash
export INFRAI_API_KEY="your-key"
./scripts/run-example.sh
```

Expected result:

```text
Snapshot stored at creator-learning-demo-.../creators/teacher-ada/2026-09-27/nightly-snapshot.json (356 bytes)
Example object and bucket deleted; post-deletion listing verified: creator-learning-demo-...
```

The date and byte count follow the run's input. For a retained migration rehearsal, run `NightlySnapshotApplication --once` directly using the compiled `build/classes` classpath. Without `--once` and `--cleanup`, the application stays up and schedules the previous day's snapshot at `02:00` in the configured zone.

## The lesson encoded in the service

`CreatorSnapshot` is the reusable module: it names the three records a learning business needs to preserve and chooses the stable object key. `CreatorNightlySnapshotService` makes the business decision visible: a night with any delivery, subscriber, or processing change is uploaded, while a night with no changes produces no object. The application entry point supplies a concrete worked example and owns startup setup and scheduling.

The one real gotcha is retry identity: the creator and snapshot date form a stable object key, so rerunning the same lesson day targets the same snapshot. Each presign request uses a fresh `idempotency_key` containing the bucket, object key, and a random UUID so separate buckets cannot collide and later runs cannot replay an expired URL. Transport retries of that request retain its identity.

Configuration is layered over teaching-friendly defaults:

| Environment variable | Default | Meaning |
| --- | --- | --- |
| `INFRAI_API_KEY` | required | Bearer credential read only at runtime |
| `SNAPSHOT_BUCKET` | `creator-learning-snapshots` | Bucket created during application startup |
| `SNAPSHOT_ZONE` | `UTC` | Zone used for the nightly boundary |
| `SNAPSHOT_TIME` | `02:00` | Local schedule in `HH:mm` form |
| `SIGNED_URL_SECONDS` | `900` | Lifetime of the upload URL |

## Verify the business decision

The focused test feeds one snapshot containing a workbook delivery, an active course subscriber, and a captioned lesson, then expects a stable dated key and a publish decision; it also feeds an empty night and expects that night to be skipped.

```bash
./scripts/test.sh
```

Expected result:

```text
PASS: changed snapshot publishes at a stable key; empty snapshot is skipped
```

## Cut over from cron and the AWS CLI

1. Set `INFRAI_API_KEY`, bucket, zone, and schedule in the service environment, then run `./scripts/run-example.sh` to verify upload and cleanup. For a retained rehearsal, run `java -cp build/classes learning.snapshot.NightlySnapshotApplication --once`.
2. Compare the rehearsal JSON with the incumbent export for the same creator and date, including all three arrays and the dated object key.
3. Deploy the long-running entry point without `--once`, leave the old cron entry disabled but available, and observe the first scheduled upload receipt.
4. Record the new service as owner of the nightly boundary only after the object is present at the expected dated key.

Rollback is equally concrete: stop the Java service, restore the previous cron entry, and resume its next scheduled run. Because each snapshot destination is derived from creator plus date, the handback retains a clear per-night comparison point and does not require renaming stored teaching records.

## Scope

The example deliberately starts from in-memory domain records so the storage and scheduling decision stays readable. In an application, replace `publishTeachingExample` with queries against the course, subscriber, and processing stores; keep the `CreatorSnapshot` boundary and the upload service unchanged.

## Wiring it up for real: Java Creator Nightly Snapshots

The snippet above stays copy-paste simple. Before you ship, a few **required** steps: The details below apply to Java Creator Nightly Snapshots.

**Account & key**

**Java Creator Nightly Snapshots:** One key from the [Infrai console](https://infrai.cc) (Google/GitHub sign-in, **$2 sign-up credit**) covers every capability under one wallet and one bill. Account, credit and limits: https://docs.infrai.cc.

**Java Creator Nightly Snapshots: Storage**
- **Java Creator Nightly Snapshots:** Create the bucket with the right ACL/region up front (`POST /v1/storage/bucket/create`); set CORS for browser uploads (`POST /v1/storage/bucket/set_cors`).
- **Java Creator Nightly Snapshots:** Presigned URLs expire — set the shortest workable lifetime. Persistent objects bill by GB·month; set a TTL/lifecycle so unused blobs are reclaimed.

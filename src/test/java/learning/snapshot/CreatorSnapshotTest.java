package learning.snapshot;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

public final class CreatorSnapshotTest {
    public static void main(String[] args) {
        CreatorSnapshot changed = new CreatorSnapshot(
                "teacher-ada", LocalDate.parse("2026-09-26"),
                List.of(new CreatorSnapshot.AssetDelivery("workbook-v2", "learner-42", true)),
                List.of(new CreatorSnapshot.SubscriberUpdate("learner-42", "algebra-1", "active")),
                List.of(new CreatorSnapshot.ContentProcessing("lesson-7", "captioned")));
        check(changed.hasChanges(), "a snapshot with learning activity must publish");
        check(changed.objectKey().equals("creators/teacher-ada/2026-09-26/nightly-snapshot.json"),
                "the object key must be stable across retries");
        String json = new String(changed.toJsonBytes(), StandardCharsets.UTF_8);
        check(json.contains("\"asset_deliveries\":[{\"asset_id\":\"workbook-v2\""),
                "the payload must retain asset delivery evidence");

        CreatorSnapshot empty = new CreatorSnapshot("teacher-ada", LocalDate.parse("2026-09-26"),
                List.of(), List.of(), List.of());
        check(!empty.hasChanges(), "an empty learning day must not publish an object");
        System.out.println("PASS: changed snapshot publishes at a stable key; empty snapshot is skipped");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}

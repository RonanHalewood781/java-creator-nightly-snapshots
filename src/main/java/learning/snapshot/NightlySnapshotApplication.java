package learning.snapshot;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class NightlySnapshotApplication {
    private NightlySnapshotApplication() {}

    public static void main(String[] args) throws Exception {
        SnapshotConfig config = SnapshotConfig.fromEnvironment(System.getenv());
        boolean cleanup = List.of(args).contains("--cleanup");
        if (cleanup && !List.of(args).contains("--once")) {
            throw new IllegalArgumentException("--cleanup requires --once and a dedicated empty bucket");
        }
        InfraiStorageClient storage = new InfraiStorageClient(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), config.apiKey());
        storage.createBucket(config.bucket());
        CreatorNightlySnapshotService service = new CreatorNightlySnapshotService(config, storage);

        if (List.of(args).contains("--once")) {
            LocalDate date = LocalDate.now(config.zone());
            try {
                publishTeachingExample(service, date);
            } finally {
                if (cleanup) {
                    storage.cleanupExample(config.bucket(), "creators/teacher-ada/" + date + "/nightly-snapshot.json");
                }
            }
            return;
        }

        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        long initialDelay = secondsUntilNextRun(config);
        scheduler.scheduleAtFixedRate(
                () -> runScheduled(service, config), initialDelay, TimeUnit.DAYS.toSeconds(1), TimeUnit.SECONDS);
        System.out.println("Nightly snapshot scheduled for " + config.nightlyTime() + " " + config.zone());
    }

    private static void runScheduled(CreatorNightlySnapshotService service, SnapshotConfig config) {
        try {
            publishTeachingExample(service, LocalDate.now(config.zone()).minusDays(1));
        } catch (Exception exception) {
            System.err.println("Snapshot run did not complete: " + exception.getMessage());
        }
    }

    private static void publishTeachingExample(CreatorNightlySnapshotService service, LocalDate date) throws Exception {
        CreatorSnapshot snapshot = new CreatorSnapshot(
                "teacher-ada",
                date,
                List.of(new CreatorSnapshot.AssetDelivery("calculus-workbook", "learner-42", true)),
                List.of(new CreatorSnapshot.SubscriberUpdate("learner-42", "calculus-101", "active")),
                List.of(new CreatorSnapshot.ContentProcessing("lesson-derivatives", "captioned")));
        CreatorNightlySnapshotService.SnapshotReceipt receipt = service.publish(snapshot).orElseThrow();
        System.out.println("Snapshot stored at " + receipt.bucket() + "/" + receipt.key()
                + " (" + receipt.bytes() + " bytes)");
    }

    private static long secondsUntilNextRun(SnapshotConfig config) {
        ZonedDateTime now = ZonedDateTime.now(config.zone());
        ZonedDateTime next = now.toLocalDate().atTime(config.nightlyTime()).atZone(config.zone());
        if (!next.isAfter(now)) next = next.plusDays(1);
        return Duration.between(now, next).toSeconds();
    }
}

package learning.snapshot;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Map;

public record SnapshotConfig(
        String apiKey,
        String bucket,
        ZoneId zone,
        LocalTime nightlyTime,
        Duration signedUrlLifetime) {

    public static SnapshotConfig fromEnvironment(Map<String, String> environment) {
        String apiKey = required(environment, "INFRAI_API_KEY");
        String bucket = environment.getOrDefault("SNAPSHOT_BUCKET", "creator-learning-snapshots");
        ZoneId zone = ZoneId.of(environment.getOrDefault("SNAPSHOT_ZONE", "UTC"));
        LocalTime nightlyTime = LocalTime.parse(environment.getOrDefault("SNAPSHOT_TIME", "02:00"));
        long lifetimeSeconds = Long.parseLong(environment.getOrDefault("SIGNED_URL_SECONDS", "900"));
        return new SnapshotConfig(apiKey, bucket, zone, nightlyTime, Duration.ofSeconds(lifetimeSeconds));
    }

    private static String required(Map<String, String> environment, String name) {
        String value = environment.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must be set");
        }
        return value;
    }
}

package learning.snapshot;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

public record CreatorSnapshot(
        String creatorId,
        LocalDate snapshotDate,
        List<AssetDelivery> assetDeliveries,
        List<SubscriberUpdate> subscriberUpdates,
        List<ContentProcessing> contentProcessing) {

    public CreatorSnapshot {
        assetDeliveries = List.copyOf(assetDeliveries);
        subscriberUpdates = List.copyOf(subscriberUpdates);
        contentProcessing = List.copyOf(contentProcessing);
    }

    public boolean hasChanges() {
        return !assetDeliveries.isEmpty() || !subscriberUpdates.isEmpty() || !contentProcessing.isEmpty();
    }

    public String objectKey() {
        return "creators/" + safeSegment(creatorId) + "/" + snapshotDate + "/nightly-snapshot.json";
    }

    public byte[] toJsonBytes() {
        String json = "{\"creator_id\":\"" + escape(creatorId) + "\",\"snapshot_date\":\"" + snapshotDate
                + "\",\"asset_deliveries\":" + array(assetDeliveries.stream()
                        .map(item -> "{\"asset_id\":\"" + escape(item.assetId()) + "\",\"learner_id\":\""
                                + escape(item.learnerId()) + "\",\"delivered\":" + item.delivered() + "}").toList())
                + ",\"subscriber_updates\":" + array(subscriberUpdates.stream()
                        .map(item -> "{\"subscriber_id\":\"" + escape(item.subscriberId()) + "\",\"course_id\":\""
                                + escape(item.courseId()) + "\",\"state\":\"" + escape(item.state()) + "\"}").toList())
                + ",\"content_processing\":" + array(contentProcessing.stream()
                        .map(item -> "{\"content_id\":\"" + escape(item.contentId()) + "\",\"stage\":\""
                                + escape(item.stage()) + "\"}").toList()) + "}";
        return json.getBytes(StandardCharsets.UTF_8);
    }

    private static String array(List<String> values) {
        return "[" + String.join(",", values) + "]";
    }

    private static String safeSegment(String value) {
        if (!value.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("creatorId must be safe for an object-key segment");
        }
        return value;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    public record AssetDelivery(String assetId, String learnerId, boolean delivered) {}
    public record SubscriberUpdate(String subscriberId, String courseId, String state) {}
    public record ContentProcessing(String contentId, String stage) {}
}

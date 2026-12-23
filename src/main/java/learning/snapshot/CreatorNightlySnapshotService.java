package learning.snapshot;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;

public final class CreatorNightlySnapshotService {
    private final SnapshotConfig config;
    private final InfraiStorageClient storage;

    public CreatorNightlySnapshotService(SnapshotConfig config, InfraiStorageClient storage) {
        this.config = config;
        this.storage = storage;
    }

    public Optional<SnapshotReceipt> publish(CreatorSnapshot snapshot) throws IOException, InterruptedException {
        if (!snapshot.hasChanges()) return Optional.empty();
        String key = snapshot.objectKey();
        String operationId = config.bucket() + "/" + key + "/" + UUID.randomUUID();
        URI signedUrl = storage.presignPut(config.bucket(), key, config.signedUrlLifetime(), operationId);
        byte[] payload = snapshot.toJsonBytes();
        storage.upload(signedUrl, payload);
        return Optional.of(new SnapshotReceipt(config.bucket(), key, payload.length));
    }

    public record SnapshotReceipt(String bucket, String key, int bytes) {}
}

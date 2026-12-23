package learning.snapshot;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

public final class InfraiStorageClient {
    private static final URI BASE_URI = URI.create("https://api.infrai.cc");
    private final HttpClient http;
    private final String apiKey;

    public InfraiStorageClient(HttpClient http, String apiKey) {
        this.http = http;
        this.apiKey = apiKey;
    }

    public void createBucket(String name) throws IOException, InterruptedException {
        call("POST", "/v1/storage/bucket/create", "{\"name\":\"" + json(name) + "\"}");
    }

    public void cleanupExample(String bucket, String key) throws IOException, InterruptedException {
        try {
            call("DELETE", "/v1/storage/object/delete/" + segment(bucket) + "/" + pathSegments(key), "");
        } catch (InfraiException exception) {
            // A failed upload may never have created the object.
            if (exception.statusCode() != 404) throw exception;
        }
        String remaining = call("GET", "/v1/storage/object/list/" + segment(bucket), "");
        if (remaining.contains(key)) {
            throw new IOException("Example object is still listed after deletion");
        }
        call("DELETE", "/v1/storage/bucket/delete/" + segment(bucket), "");
        try {
            String listing = call("GET", "/v1/storage/object/list/" + segment(bucket), "");
            int items = valueStart(listing, "items");
            if (items < 0 || !listing.substring(items).matches("(?s)^\\[\\s*\\].*")) {
                throw new IOException("Example bucket listing is not empty after deletion");
            }
        } catch (InfraiException exception) {
            if (exception.statusCode() != 404) throw exception;
        }
        System.out.println("Example object and bucket deleted; post-deletion listing verified: " + bucket);
    }

    public URI presignPut(String bucket, String key, Duration lifetime, String idempotencyKey)
            throws IOException, InterruptedException {
        String path = "/v1/storage/object/presign/" + segment(bucket) + "/" + pathSegments(key);
        String body = "{\"op\":\"put\",\"expires_seconds\":" + lifetime.toSeconds()
                + ",\"content_type\":\"application/json\",\"idempotency_key\":\""
                + json(idempotencyKey) + "\"}";
        String data = call("POST", path, body);
        return URI.create(requiredString(data, "url"));
    }

    public void upload(URI signedUrl, byte[] bytes) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(signedUrl)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        HttpResponse<String> response = sendWithRateLimitRetry(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("Signed upload returned HTTP " + response.statusCode());
        }
    }

    private String call(String method, String path, String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(BASE_URI.resolve(path))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = sendWithRateLimitRetry(request);
        String envelope = response.body();
        boolean ok = requiredBoolean(envelope, "ok");
        if (!ok) {
            String error = objectValue(envelope, "error").orElse("{}");
            throw new InfraiException(optionalString(error, "code").orElse("REQUEST_REJECTED"), error,
                    response.statusCode());
        }
        if (response.statusCode() >= 500) {
            throw new IOException("Storage transport returned HTTP " + response.statusCode());
        }
        return objectValue(envelope, "data").orElseThrow(() -> new IOException("Envelope has no data object"));
    }

    private HttpResponse<String> sendWithRateLimitRetry(HttpRequest request)
            throws IOException, InterruptedException {
        for (int attempt = 0; attempt < 4; attempt++) {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 429 || attempt == 3) {
                return response;
            }
            long seconds = response.headers().firstValue("Retry-After").map(InfraiStorageClient::parseSeconds)
                    .orElse(1L << attempt);
            Thread.sleep(Math.min(seconds, 30) * 1000L);
        }
        throw new IllegalStateException("retry loop ended unexpectedly");
    }

    private static long parseSeconds(String value) {
        try { return Long.parseLong(value); } catch (NumberFormatException ignored) { return 1L; }
    }

    private static Optional<String> objectValue(String json, String field) {
        int start = valueStart(json, field);
        if (start < 0 || start >= json.length() || json.charAt(start) != '{') return Optional.empty();
        int depth = 0;
        boolean quoted = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"' && (i == 0 || json.charAt(i - 1) != '\\')) quoted = !quoted;
            if (!quoted && c == '{') depth++;
            if (!quoted && c == '}' && --depth == 0) return Optional.of(json.substring(start, i + 1));
        }
        return Optional.empty();
    }

    private static String requiredString(String json, String field) throws IOException {
        return optionalString(json, field).orElseThrow(() -> new IOException("Missing string field " + field));
    }

    private static Optional<String> optionalString(String json, String field) {
        int start = valueStart(json, field);
        if (start < 0 || start >= json.length() || json.charAt(start) != '"') return Optional.empty();
        StringBuilder value = new StringBuilder();
        for (int i = start + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"' && json.charAt(i - 1) != '\\') return Optional.of(value.toString());
            if (c == '\\' && i + 1 < json.length()) {
                char escaped = json.charAt(++i);
                value.append(escaped == 'n' ? '\n' : escaped == 'r' ? '\r' : escaped);
            } else value.append(c);
        }
        return Optional.empty();
    }

    private static boolean requiredBoolean(String json, String field) throws IOException {
        int start = valueStart(json, field);
        if (start >= 0 && json.startsWith("true", start)) return true;
        if (start >= 0 && json.startsWith("false", start)) return false;
        throw new IOException("Missing boolean field " + field);
    }

    private static int valueStart(String json, String field) {
        int key = json.indexOf("\"" + field + "\"");
        if (key < 0) return -1;
        int colon = json.indexOf(':', key + field.length() + 2);
        if (colon < 0) return -1;
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) start++;
        return start;
    }

    private static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String pathSegments(String key) {
        return String.join("/", java.util.Arrays.stream(key.split("/", -1)).map(InfraiStorageClient::segment).toList());
    }

    private static String json(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public static final class InfraiException extends IOException {
        private final String code;
        private final int statusCode;

        InfraiException(String code, String detail, int statusCode) {
            super(detail);
            this.code = code;
            this.statusCode = statusCode;
        }

        public String code() { return code; }
        public int statusCode() { return statusCode; }
    }
}

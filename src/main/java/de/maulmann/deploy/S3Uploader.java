package de.maulmann.deploy;


import de.maulmann.core.FileTracker;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Gatherers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.model.StorageClass;

/**
 * S3 transport for the deployment pipeline: uploads with bounded exponential-backoff retry, remote key
 * listing and the orphan ("ghost file") sweep.
 *
 * <p>Extracted from {@code SiteBuilderPipeline} so the transport can be reasoned about and tested apart from
 * the build/deploy phase orchestration. Method bodies are moved verbatim: upload headers, security metadata,
 * storage class and retry policy are unchanged.
 */
public final class S3Uploader {

    private static final Logger log = LoggerFactory.getLogger(S3Uploader.class);

    public static final String BUCKET_NAME = "maulmann.de";
    private static final String OUTPUT_DIR = "output";

    // --- S3 OBJECT METADATA (x-amz-meta-*); real HTTP response security headers must be set in CloudFront Response Headers Policy ---
    private static final Map<String, String> SECURITY_METADATA = Map.of(
            "x-content-type-options", "nosniff",
            "x-frame-options", "SAMEORIGIN",
            "referrer-policy", "strict-origin-when-cross-origin",
            "strict-transport-security", "max-age=63072000; includeSubDomains; preload"
    );

    private static final int MAX_UPLOAD_RETRIES = 3;
    private static final long INITIAL_RETRY_BACKOFF_MS = 250;

    private S3Uploader() {}

    public static Set<String> fetchExistingS3Keys(S3AsyncClient s3Client, String prefix) {
        Set<String> keys = new HashSet<>();
        if (s3Client == null) return keys;
        try {
            String continuationToken = null;
            boolean isDone = false;
            while (!isDone) {
                ListObjectsV2Request.Builder reqBuilder = ListObjectsV2Request.builder()
                        .bucket(BUCKET_NAME)
                        .prefix(prefix);
                if (continuationToken != null) {
                    reqBuilder.continuationToken(continuationToken);
                }
                ListObjectsV2Response res = s3Client.listObjectsV2(reqBuilder.build()).join();
                for (S3Object obj : res.contents()) {
                    keys.add(obj.key());
                }
                if (res.nextContinuationToken() == null) {
                    isDone = true;
                } else {
                    continuationToken = res.nextContinuationToken();
                }
            }
        } catch (Exception e) {
            log.warn("Could not fetch existing S3 keys for prefix {}: {}", prefix, e.getMessage());
        }
        return keys;
    }

    public static void cleanOrphanedS3Files(S3AsyncClient s3Client, DeploymentMetrics metrics) {
        try {
            Path localOutputDir = Paths.get(OUTPUT_DIR);
            List<ObjectIdentifier> objectsToDelete = new ArrayList<>();

            log.info("-> Scanning S3 bucket for pagination...");

            boolean isDone = false;
            String continuationToken = null;
            int totalS3FilesScanned = 0;

            while (!isDone) {
                ListObjectsV2Request.Builder reqBuilder = ListObjectsV2Request.builder()
                        .bucket(BUCKET_NAME);

                if (continuationToken != null) {
                    reqBuilder.continuationToken(continuationToken);
                }

                ListObjectsV2Response listRes = s3Client.listObjectsV2(reqBuilder.build()).join();

                for (S3Object s3Object : listRes.contents()) {
                    totalS3FilesScanned++;
                    String s3Key = s3Object.key();

                    if (s3Key.endsWith("-hashes.properties") || s3Key.endsWith("-timestamps.properties")) {
                        continue;
                    }

                    Path expectedLocalFile = localOutputDir.resolve(s3Key);
                    if (!Files.exists(expectedLocalFile)) {
                        objectsToDelete.add(ObjectIdentifier.builder().key(s3Key).build());
                    }
                }

                if (listRes.nextContinuationToken() == null) {
                    isDone = true;
                } else {
                    continuationToken = listRes.nextContinuationToken();
                }
            }

            log.info("-> Finished scanning {} objects in S3.", totalS3FilesScanned);

            if (!objectsToDelete.isEmpty()) {
                log.info("-> Found {} orphaned files. Deleting from S3 in batches...", objectsToDelete.size());
                metrics.orphansSwept.set(objectsToDelete.size());

                objectsToDelete.stream()
                        .gather(Gatherers.windowFixed(1000))
                        .forEach(batch -> {
                            DeleteObjectsRequest deleteReq = DeleteObjectsRequest.builder()
                                    .bucket(BUCKET_NAME)
                                    .delete(Delete.builder().objects(batch).build())
                                    .build();

                            s3Client.deleteObjects(deleteReq).join();
                            log.info("       Deleted batch of {} files.", batch.size());
                        });
                log.info("-> S3 Cleanup complete.");
            } else {
                log.info("-> S3 is perfectly in sync. No ghost files found.");
            }

        } catch (Exception e) {
            log.error("-> WARNING: Failed to clean orphaned S3 files: {}", e.getMessage());
        }
    }

    static void executeWithRetry(String s3Key, Runnable action) {
        int attempt = 0;
        long backoffMs = INITIAL_RETRY_BACKOFF_MS;
        while (true) {
            attempt++;
            try {
                action.run();
                return;
            } catch (Exception e) {
                if (attempt >= MAX_UPLOAD_RETRIES) {
                    log.error("Failed to upload {} to S3 after {} attempts: {}", s3Key, attempt, e.getMessage());
                    throw e;
                }
                log.warn("Upload attempt {} failed for {}: {}. Retrying in {} ms...",
                        attempt, s3Key, e.getMessage(), backoffMs);
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Upload interrupted for " + s3Key, ie);
                }
                backoffMs *= 2;
            }
        }
    }

    public static void uploadBytes(S3AsyncClient s3Client, String s3Key, byte[] data, String contentType, String contentEncoding, String cacheControl, AtomicInteger counter, FileTracker tracker, Path localFile, String preCalculatedHash) {
        uploadBytes(s3Client, s3Key, data, contentType, contentEncoding, cacheControl, null, counter, tracker, localFile, preCalculatedHash);
    }

    public static void uploadBytes(S3AsyncClient s3Client, String s3Key, byte[] data, String contentType, String contentEncoding, String cacheControl, String websiteRedirectLocation, AtomicInteger counter, FileTracker tracker, Path localFile, String preCalculatedHash) {
        if (s3Client == null) return;

        PutObjectRequest.Builder builder = PutObjectRequest.builder()
                .bucket(BUCKET_NAME)
                .key(s3Key)
                .contentType(contentType)
                .contentEncoding(contentEncoding)
                .contentLanguage("en-US")
                .cacheControl(cacheControl)
                .metadata(SECURITY_METADATA);
        if (websiteRedirectLocation != null && !websiteRedirectLocation.isBlank()) {
            builder.websiteRedirectLocation(websiteRedirectLocation);
        }
        PutObjectRequest request = builder.build();

        executeWithRetry(s3Key, () -> s3Client.putObject(request, AsyncRequestBody.fromBytes(data)).join());

        if (tracker != null && localFile != null) {
            tracker.updateHash(localFile, preCalculatedHash);
        }
        counter.incrementAndGet();
    }

    public static void uploadRawFile(S3AsyncClient s3Client, Path localFile, String s3Key, String contentType, String cacheControl, AtomicInteger counter, FileTracker tracker, String preCalculatedHash) {
        if (s3Client == null) return;

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(BUCKET_NAME)
                .key(s3Key)
                .contentType(contentType)
                .contentLanguage("en-US")
                .cacheControl(cacheControl)
                .metadata(SECURITY_METADATA)
                .storageClass(StorageClass.INTELLIGENT_TIERING)
                .build();

        executeWithRetry(s3Key, () -> s3Client.putObject(request, AsyncRequestBody.fromFile(localFile)).join());

        if (tracker != null && localFile != null) {
            tracker.updateHash(localFile, preCalculatedHash);
        }
        counter.incrementAndGet();
    }
}

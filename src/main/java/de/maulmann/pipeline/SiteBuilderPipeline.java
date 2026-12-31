package de.maulmann.pipeline;


import de.maulmann.core.FileTracker;
import de.maulmann.core.SharedTemplates;
import de.maulmann.core.TimestampTracker;
import de.maulmann.core.UrlRedirects;
import de.maulmann.deploy.DeploymentMetrics;
import de.maulmann.deploy.S3Uploader;
import de.maulmann.deploy.WebAssetUploader;
import de.maulmann.deploy.WebAssetUploader.WebAssetSpec;
import de.maulmann.firebase.FirestoreRatingInjector;
import de.maulmann.media.ImageConverter;
import de.maulmann.model.CardData;
import de.maulmann.pages.CardPageGenerator;
import de.maulmann.pages.FileGenerator;
import de.maulmann.seo.IndexNowService;
import de.maulmann.seo.SitemapGenerator;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProviderChain;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.http.nio.netty.NettyNioAsyncHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudfront.CloudFrontClient;
import software.amazon.awssdk.services.cloudfront.model.CreateInvalidationRequest;
import software.amazon.awssdk.services.cloudfront.model.InvalidationBatch;
import software.amazon.awssdk.services.s3.S3AsyncClient;

public class SiteBuilderPipeline {

    private static final String OUTPUT_DIR = "output";
    private static final String IMAGES_DIR = "output/images";
    private static final Region REGION = Region.EU_CENTRAL_1;

    // --- CLOUDFRONT CONFIG ---
    private static final String CLOUDFRONT_DIST_ID = "E2R4RQKEX6C6Y6";

    private static final Logger log = LoggerFactory.getLogger(SiteBuilderPipeline.class);

    public static AwsCredentialsProvider resolveAwsCredentialsProvider() {
        return AwsCredentialsProviderChain.builder()
                .credentialsProviders(
                        DefaultCredentialsProvider.builder().build(),
                        ProfileCredentialsProvider.create("JavaSDKUser")
                )
                .build();
    }

    public static void main(String[] args) {
        long pipelineStart = System.currentTimeMillis();
        log.info("==================================================");
        log.info("🚀 STARTING MASTER BUILD PIPELINE");
        log.info("==================================================");

        boolean forceSync = false;
        boolean reconcile = false;
        if (args != null) {
            for (String arg : args) {
                if ("--force-sync".equalsIgnoreCase(arg) || "-f".equalsIgnoreCase(arg)) {
                    forceSync = true;
                } else if ("--reconcile".equalsIgnoreCase(arg) || "-r".equalsIgnoreCase(arg)) {
                    reconcile = true;
                }
            }
        }
        if (forceSync) {
            log.info("⚡ Force-Sync mode enabled: ignoring cached hashes for remote image upload.");
        }
        if (reconcile) {
            log.info("🔍 Reconciliation mode enabled: auditing remote S3 images against local output.");
        }

        DeploymentMetrics metrics = new DeploymentMetrics();

        try (S3AsyncClient s3AsyncClient = S3AsyncClient.builder()
                .region(REGION)
                .credentialsProvider(resolveAwsCredentialsProvider())
                .httpClientBuilder(NettyNioAsyncHttpClient.builder()
                        .maxConcurrency(500)
                        .connectionAcquisitionTimeout(Duration.ofSeconds(60))
                )
                .build()) {

            // Initialisiere den Hash-Cache für Smart-Uploads
            FileTracker tracker = new FileTracker(OUTPUT_DIR + "/sync-hashes.properties");
            TimestampTracker timeTracker = new TimestampTracker(OUTPUT_DIR + "/generation-timestamps.properties");

            long p1_2Start = System.currentTimeMillis();
            List<CardData> cards = buildLocalArtifacts(timeTracker, tracker);
            metrics.phase1_2Ms = System.currentTimeMillis() - p1_2Start;
            if (cards != null) {
                metrics.totalCards.set(cards.size());
            }

            boolean hasAwsCredentials = false;
            try {
                resolveAwsCredentialsProvider().resolveCredentials();
                hasAwsCredentials = true;
            } catch (Exception _) {
                log.info("ℹ️ Local build: AWS credentials not found. Skipping S3 upload & compression phases.");
            }

            if (hasAwsCredentials) {
                try {
                    // --- PHASE 3: Compress & Upload HTML/CSS/JS/XML ---
                    log.info("\n[PHASE 3] Minifying, Compressing, and Uploading Web Files...");
                    long p3Start = System.currentTimeMillis();
                    processAndUploadWebFiles(s3AsyncClient, tracker, metrics);
                    metrics.phase3Ms = System.currentTimeMillis() - p3Start;

                    // --- PHASE 4: Upload Images (No Compression) ---
                    log.info("\n[PHASE 4] Syncing Images to S3...");
                    long p4Start = System.currentTimeMillis();
                    processAndUploadImages(s3AsyncClient, tracker, metrics, forceSync, reconcile);
                    metrics.phase4Ms = System.currentTimeMillis() - p4Start;

                    // --- PHASE 4.5: Clean up Orphaned Files on S3 ---
                    log.info("\n[PHASE 4.5] Sweeping S3 for ghost files...");
                    long p45Start = System.currentTimeMillis();
                    S3Uploader.cleanOrphanedS3Files(s3AsyncClient, metrics);
                    metrics.phase45Ms = System.currentTimeMillis() - p45Start;

                    // --- PHASE 5: Sync Sitemaps to S3 ---
                    log.info("\n[PHASE 5] Syncing Sitemaps to S3...");
                    long p5Start = System.currentTimeMillis();
                    processAndUploadSitemaps(s3AsyncClient, tracker, metrics);
                    metrics.phase5Ms = System.currentTimeMillis() - p5Start;

                    // --- PHASE 6: Invalidate CDN Cache ---
                    long p6Start = System.currentTimeMillis();
                    invalidateCloudFrontCache();
                    metrics.phase6Ms = System.currentTimeMillis() - p6Start;
                } catch (Exception e) {
                    if (isSdkClientException(e)) {
                        log.info("ℹ️ Local build: AWS credentials not found. Skipping S3 upload phases.");
                    } else {
                        throw e;
                    }
                } finally {
                    tracker.save();
                }
            } else {
                tracker.save();
            }

            // --- PHASE 7: Notify IndexNow API ---
            log.info("\n[PHASE 7] Submitting updated card URLs to IndexNow API...");
            long p7Start = System.currentTimeMillis();
            try {
                CompletableFuture<Void> indexNowFuture = IndexNowService.flushQueueAsync();
                if (indexNowFuture != null) {
                    indexNowFuture.join();
                }
            } catch (Exception e) {
                log.error("⚠️ IndexNow submission error: {}", e.getMessage());
            } finally {
                IndexNowService.shutdown();
                metrics.phase7Ms = System.currentTimeMillis() - p7Start;
            }

            long totalDuration = System.currentTimeMillis() - pipelineStart;
            printDeploymentReport(totalDuration, metrics, hasAwsCredentials);

        } catch (Exception e) {
            log.error("\n❌ PIPELINE FAILED: {}", e.getMessage());
        }
    }

    private static void processAndUploadWebFiles(S3AsyncClient s3Client, FileTracker tracker, DeploymentMetrics metrics) throws Exception {
        Path outputDir = Paths.get(OUTPUT_DIR);
        Map<String, String> redirects = UrlRedirects.load();
        AtomicInteger uploadCount = metrics.webFilesUploaded;
        AtomicInteger skipCount = metrics.webFilesSkipped;

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            try (Stream<Path> paths = Files.walk(outputDir)) {
                paths.filter(Files::isRegularFile).forEach(file -> {
                    String fileName = file.getFileName().toString().toLowerCase();
                    String s3Key = outputDir.relativize(file).toString().replace("\\", "/");

                    if (fileName.equalsIgnoreCase(".ds_store")
                            || fileName.equals("missingimages.txt")
                            || fileName.equals("duplicates.txt")
                            || (fileName.startsWith("sitemap") && fileName.endsWith(".xml"))
                            || fileName.endsWith(".xml.gz")
                            || fileName.endsWith(".properties")) {
                        return;
                    }

                    String currentHash = tracker.getHash(file);
                    String storedHash = tracker.getStoredHash(file);
                    if (currentHash != null && currentHash.equals(storedHash)) {
                        skipCount.incrementAndGet();
                        return;
                    }

                    String redirectTarget = redirects.get(s3Key);
                    String websiteRedirectLocation = redirectTarget != null
                            ? UrlRedirects.toWebsiteRedirectLocation(redirectTarget)
                            : null;

                    executor.submit(() -> {
                        try {
                            WebAssetSpec spec = WebAssetUploader.resolveWebAsset(fileName);
                            if (spec != null) {
                                WebAssetUploader.uploadWebAsset(s3Client, file, s3Key, spec, metrics, tracker, currentHash, websiteRedirectLocation);
                            }
                        } catch (Exception e) {
                            if (!isSdkClientException(e)) {
                                log.error("Failed to process {}: {}", fileName, e.getMessage());
                            }
                        }
                    });
                });
            }
        }

        log.info("-> Uploaded {} web files. (Skipped {} unmodified files).", uploadCount.get(), skipCount.get());
    }


    public static void processAndUploadImages(S3AsyncClient s3Client, FileTracker tracker, DeploymentMetrics metrics, boolean forceSync, boolean reconcile) throws Exception {
        Path imagesDir = Paths.get(IMAGES_DIR);
        Path faviconDir = Paths.get(OUTPUT_DIR, "favicon");
        Path outputDir = Paths.get(OUTPUT_DIR);

        if (!Files.exists(imagesDir) && !Files.exists(faviconDir)) {
            log.info("-> Images and favicon directories not found, skipping phase.");
            return;
        }

        AtomicInteger uploadCount = metrics.imagesUploaded;
        AtomicInteger skipCount = metrics.imagesSkipped;

        Set<String> existingRemoteKeys = null;
        if (reconcile && s3Client != null) {
            log.info("-> [Reconciliation] Auditing remote S3 images in bucket '{}'...", S3Uploader.BUCKET_NAME);
            existingRemoteKeys = S3Uploader.fetchExistingS3Keys(s3Client, "images/");
            log.info("-> [Reconciliation] Found {} existing image objects in S3.", existingRemoteKeys.size());
        }

        final Set<String> remoteKeys = existingRemoteKeys;

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            if (Files.exists(imagesDir)) {
                try (Stream<Path> paths = Files.walk(imagesDir)) {
                    paths.filter(Files::isRegularFile).forEach(file -> {
                        String fileName = file.getFileName().toString().toLowerCase();
                        String contentType = WebAssetUploader.determineImageContentType(fileName);

                        if (contentType != null) {
                            String s3Key = outputDir.relativize(file).toString().replace("\\", "/");
                            String currentHash = tracker.getHash(file);
                            String storedHash = tracker.getStoredHash(file);

                            boolean isMissingRemote = (remoteKeys != null && !remoteKeys.contains(s3Key));
                            if (!forceSync && !isMissingRemote && currentHash != null && currentHash.equals(storedHash)) {
                                skipCount.incrementAndGet();
                                return;
                            }

                            if (isMissingRemote && currentHash != null && currentHash.equals(storedHash)) {
                                log.info("-> [Reconcile] Detected image missing on S3 despite cached hash: {}", s3Key);
                            }

                            executor.submit(() -> {
                                try {
                                    metrics.imageBytes.addAndGet(Files.size(file));
                                    S3Uploader.uploadRawFile(s3Client, file, s3Key, contentType, WebAssetUploader.CACHE_LONG, uploadCount, tracker, currentHash);
                                } catch (Exception e) {
                                    log.error("Failed to process upload for image {}: {}", fileName, e.getMessage());
                                }
                            });
                        }
                    });
                }
            }

            if (Files.exists(faviconDir)) {
                try (Stream<Path> paths = Files.walk(faviconDir)) {
                    paths.filter(Files::isRegularFile).forEach(file -> {
                        String fileName = file.getFileName().toString().toLowerCase();
                        if (fileName.endsWith(".ico")) {
                            // Phase 3 already handles .ico files.
                            return;
                        }
                        String contentType = WebAssetUploader.determineImageContentType(fileName);
                        if (contentType != null) {
                            String s3Key = outputDir.relativize(file).toString().replace("\\", "/");
                            String currentHash = tracker.getHash(file);
                            String storedHash = tracker.getStoredHash(file);

                            if (!forceSync && currentHash != null && currentHash.equals(storedHash)) {
                                skipCount.incrementAndGet();
                                return;
                            }

                            executor.submit(() -> {
                                try {
                                    metrics.imageBytes.addAndGet(Files.size(file));
                                    S3Uploader.uploadRawFile(s3Client, file, s3Key, contentType, WebAssetUploader.CACHE_LONG, uploadCount, tracker, currentHash);
                                } catch (Exception e) {
                                    log.error("Failed to process upload for favicon {}: {}", fileName, e.getMessage());
                                }
                            });
                        }
                    });
                }
            }
        }

        log.info("-> Synced {} images/favicons. (Skipped {} unmodified files).", uploadCount.get(), skipCount.get());
    }


    private static void processAndUploadSitemaps(S3AsyncClient s3Client, FileTracker tracker, DeploymentMetrics metrics) throws Exception {
        Path outputDir = Paths.get(OUTPUT_DIR);
        List<File> sitemapFiles = new ArrayList<>();

        if (Files.exists(outputDir)) {
            try (Stream<Path> paths = Files.walk(outputDir)) {
                paths.filter(Files::isRegularFile)
                        .map(Path::toFile)
                        .filter(f -> f.getName().startsWith("sitemap") && f.getName().endsWith(".xml"))
                        .forEach(sitemapFiles::add);
            }
        }

        if (sitemapFiles.isEmpty()) {
            log.error("-> WARNING: No sitemap XML files found. Skipping Sitemap upload.");
            return;
        }

        AtomicInteger count = metrics.sitemapsUploaded;
        int skipped = 0;

        for (File sitemapFile : sitemapFiles) {
            Path sitemapPath = sitemapFile.toPath();
            String s3Key = sitemapFile.getName();
            String currentHash = tracker.getHash(sitemapPath);
            String storedHash = tracker.getStoredHash(sitemapPath);
            if (currentHash != null && currentHash.equals(storedHash)) {
                skipped++;
                metrics.webFilesSkipped.incrementAndGet();
                continue;
            }

            S3Uploader.uploadRawFile(s3Client, sitemapPath, s3Key, "application/xml; charset=utf-8", WebAssetUploader.CACHE_SHORT, count, tracker, currentHash);
            log.info("-> Uploaded sitemap {} to S3", s3Key);
        }
        if (skipped > 0) {
            log.info("-> Skipped {} unmodified sitemap file(s).", skipped);
        }
    }


    private static void invalidateCloudFrontCache() {
        log.info("\n[PHASE 6] Invalidating CloudFront Edge Caches...");

        if (CLOUDFRONT_DIST_ID.equals("YOUR_DISTRIBUTION_ID_HERE")) {
            log.info("-> WARNING: CloudFront ID not set. Skipping invalidation.");
            return;
        }

        try (CloudFrontClient cloudFrontClient = CloudFrontClient.builder()
                .region(Region.AWS_GLOBAL)
                .credentialsProvider(resolveAwsCredentialsProvider())
                .build()) {

            software.amazon.awssdk.services.cloudfront.model.Paths cfPaths =
                    software.amazon.awssdk.services.cloudfront.model.Paths.builder()
                            .quantity(1)
                            .items("/*")
                            .build();

            InvalidationBatch batch = InvalidationBatch.builder()
                    .paths(cfPaths)
                    .callerReference(String.valueOf(System.currentTimeMillis()))
                    .build();

            CreateInvalidationRequest request = CreateInvalidationRequest.builder()
                    .distributionId(CLOUDFRONT_DIST_ID)
                    .invalidationBatch(batch)
                    .build();

            cloudFrontClient.createInvalidation(request);
            log.info("-> Successfully requested CloudFront invalidation for '/*'");

        } catch (Exception e) {
            log.error("-> WARNING: Failed to invalidate CloudFront: {}", e.getMessage());
        }
    }


    // ------------------------------------------------------------------------------------------------------
    // API kept for stability. Implementations live in S3Uploader / WebAssetUploader; these delegates mean the
    // existing callers and tests did not have to change when this class was split.
    // ------------------------------------------------------------------------------------------------------

    /** @see WebAssetUploader#resolveWebAsset(String) */
    public static WebAssetSpec resolveWebAsset(String fileName) {
        return WebAssetUploader.resolveWebAsset(fileName);
    }

    /** @see WebAssetUploader#uploadWebAsset(S3AsyncClient, Path, String, WebAssetSpec, DeploymentMetrics, FileTracker, String) */
    public static void uploadWebAsset(S3AsyncClient s3Client, Path file, String s3Key, WebAssetSpec spec,
                                      DeploymentMetrics metrics, FileTracker tracker, String currentHash) throws Exception {
        WebAssetUploader.uploadWebAsset(s3Client, file, s3Key, spec, metrics, tracker, currentHash);
    }

    /** @see S3Uploader#fetchExistingS3Keys(S3AsyncClient, String) */
    public static Set<String> fetchExistingS3Keys(S3AsyncClient s3Client, String prefix) {
        return S3Uploader.fetchExistingS3Keys(s3Client, prefix);
    }

    /** @see S3Uploader#uploadBytes(S3AsyncClient, String, byte[], String, String, String, AtomicInteger, FileTracker, Path, String) */
    public static void uploadBytes(S3AsyncClient s3Client, String s3Key, byte[] data, String contentType,
                                   String contentEncoding, String cacheControl, AtomicInteger counter,
                                   FileTracker tracker, Path localFile, String preCalculatedHash) {
        S3Uploader.uploadBytes(s3Client, s3Key, data, contentType, contentEncoding, cacheControl, counter,
                tracker, localFile, preCalculatedHash);
    }

    /** @see S3Uploader#uploadRawFile(S3AsyncClient, Path, String, String, String, AtomicInteger, FileTracker, String) */
    public static void uploadRawFile(S3AsyncClient s3Client, Path localFile, String s3Key, String contentType,
                                     String cacheControl, AtomicInteger counter, FileTracker tracker,
                                     String preCalculatedHash) {
        S3Uploader.uploadRawFile(s3Client, localFile, s3Key, contentType, cacheControl, counter, tracker,
                preCalculatedHash);
    }

    /**
     * True if the failure is (or is directly caused by) an AWS SdkClientException, e.g. missing credentials in a
     * local build. Kept as the original class-name match on purpose: an {@code instanceof} check would also match
     * subclasses (timeouts etc.) and silently change production error handling.
     */
    public static boolean isSdkClientException(Throwable e) {
        return e.toString().contains("SdkClientException")
                || (e.getCause() != null && e.getCause().toString().contains("SdkClientException"));
    }


    public static void printDeploymentReport(long totalMs, DeploymentMetrics metrics, boolean isProd) {
        long rawWeb = metrics.rawWebBytes.get();
        long compWeb = metrics.compressedWebBytes.get();
        long imgBytes = metrics.imageBytes.get();
        long totalTransferred = compWeb + imgBytes;
        long bytesSaved = Math.max(0, rawWeb - compWeb);
        double savingPct = rawWeb > 0 ? ((double) bytesSaved / rawWeb) * 100.0 : 0.0;

        StringBuilder sb = new StringBuilder();
        sb.append("\n");
        sb.append("================================================================================\n");
        sb.append("📊 ").append(isProd ? "PRODUCTION DEPLOYMENT & METRICS REPORT" : "LOCAL BUILD & METRICS REPORT").append("\n");
        sb.append("================================================================================\n");
        sb.append("🎴 Cards & Content Assets:\n");
        sb.append(String.format("   • Total Cards Processed:      %,d%n", metrics.totalCards.get()));
        sb.append(String.format("   • Generation & Conversion:    %,d ms%n", metrics.phase1_2Ms));
        sb.append("\n");
        if (isProd) {
            sb.append("📦 AWS S3 Cloud Sync & Data Transfer:\n");
            sb.append(String.format("   • Web Assets (HTML/CSS/JS):   %,d uploaded (%,d skipped - cached)%n", metrics.webFilesUploaded.get(), metrics.webFilesSkipped.get()));
            sb.append(String.format("   • Images (AVIF / Scans):      %,d uploaded (%,d skipped - cached)%n", metrics.imagesUploaded.get(), metrics.imagesSkipped.get()));
            sb.append(String.format("   • Sitemaps & Feeds:           %,d uploaded%n", metrics.sitemapsUploaded.get()));
            sb.append(String.format("   • Ghost Files Swept:          %,d removed%n", metrics.orphansSwept.get()));
            sb.append(String.format("   • Raw Web File Volume:        %,.1f KB%n", rawWeb / 1024.0));
            sb.append(String.format("   • Transferred Web Volume:     %,.1f KB%n", compWeb / 1024.0));
            sb.append(String.format("   • Brotli Bandwidth Saved:     %,.1f KB (%.1f%% reduction)%n", bytesSaved / 1024.0, savingPct));
            sb.append(String.format("   • Total S3 Volume Transferred: %,.1f KB%n", totalTransferred / 1024.0));
            sb.append("\n");
            sb.append("⏱️ Phase Execution Breakdown:\n");
            sb.append(String.format("   • [Phase 1 & 2] Local Build:  %,d ms%n", metrics.phase1_2Ms));
            sb.append(String.format("   • [Phase 3] Web Assets Sync:  %,d ms%n", metrics.phase3Ms));
            sb.append(String.format("   • [Phase 4] Images Sync:      %,d ms%n", metrics.phase4Ms));
            sb.append(String.format("   • [Phase 4.5] S3 Ghost Sweep: %,d ms%n", metrics.phase45Ms));
            sb.append(String.format("   • [Phase 5] Sitemaps Sync:    %,d ms%n", metrics.phase5Ms));
            sb.append(String.format("   • [Phase 6] CloudFront Edge:  %,d ms%n", metrics.phase6Ms));
            sb.append(String.format("   • [Phase 7] IndexNow Ping:    %,d ms%n", metrics.phase7Ms));
            sb.append("   -----------------------------------------------------------------------------\n");
        }
        sb.append(String.format("   • TOTAL EXECUTION TIME:       %,d ms%n", totalMs));
        sb.append("================================================================================\n");
        log.info(sb.toString());
    }


    /**
     * Builds all local HTML files, sitemaps, and images.
     * Shared identically between SiteBuilderPipeline (Production) and LocalDevPipeline (Local Preview).
     */
    public static List<CardData> buildLocalArtifacts(TimestampTracker timeTracker, FileTracker tracker) {
        // Compute multi-file BUILD_ID across core CSS, JS, and template resources for reliable cache busting.
        SharedTemplates.refreshBuildId();

        // Prefetch latest Firestore ratings into cache before generation starts
        FirestoreRatingInjector.prefetchRatings();

        // --- PARALLEL PHASES: HTML Generation & Image AVIF Conversion ---
        log.info("\n[PHASE 1 & 2] Launching HTML Generation and Image AVIF Conversion in parallel...");

        AtomicReference<List<CardData>> generatedCards = new AtomicReference<>();
        Future<?> htmlPhase;
        Future<?> imagePhase;
        try (ExecutorService phaseExecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            htmlPhase = phaseExecutor.submit(() -> {
                log.info("  -> [PHASE 1] Generating HTML files and Sitemap...");
                FileGenerator.setTimestampTracker(timeTracker);
                CardPageGenerator.setTimestampTracker(timeTracker);
                SitemapGenerator.setTimestampTracker(timeTracker);

                FileGenerator.copyResources();
                IndexNowService.ensureValidationFile();
                FileGenerator.buildCollectionOverview();
                FileGenerator.buildOtherCollections();
                FileGenerator.buildStaticPages();
                List<CardData> cards = CardPageGenerator.run(false);
                UrlRedirects.writeStaticRedirects(Paths.get(OUTPUT_DIR));
                generatedCards.set(cards);

                SitemapGenerator.generate(cards); // Sitemap & robots.txt now ready
                timeTracker.save();
            });

            imagePhase = phaseExecutor.submit(() -> {
                log.info("  -> [PHASE 2] Converting images to AVIF ...");
                ImageConverter.main(new String[]{"--no-report"});
            });
        }

        // The executor has drained; surface any failure instead of silently continuing with partial output.
        awaitPhase("PHASE 1 (HTML generation)", htmlPhase);
        awaitPhase("PHASE 2 (image conversion)", imagePhase);

        // --- POST-PHASE: Refresh image keys and update MissingImages.txt now that AVIF conversion is complete ---
        List<CardData> cards = generatedCards.get();
        if (cards != null && !cards.isEmpty()) {
            CardPageGenerator.refreshExistingImageKeys();
            CardPageGenerator.generateMissingImagesReport(cards);
        }
        return cards;
    }

    private static void awaitPhase(String name, Future<?> future) {
        try {
            future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(name + " interrupted", e);
        } catch (ExecutionException e) {
            log.error("{} failed", name, e.getCause());
            throw new IllegalStateException(name + " failed", e.getCause());
        }
    }

}

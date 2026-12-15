package de.maulmann.deploy;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Mutable counters and timing metrics accumulated during a build/deployment pipeline run. */
public class DeploymentMetrics {
    public long phase1_2Ms = 0;
    public long phase3Ms = 0;
    public long phase4Ms = 0;
    public long phase45Ms = 0;
    public long phase5Ms = 0;
    public long phase6Ms = 0;
    public long phase7Ms = 0;

    public final AtomicInteger totalCards = new AtomicInteger(0);
    public final AtomicInteger webFilesUploaded = new AtomicInteger(0);
    public final AtomicInteger webFilesSkipped = new AtomicInteger(0);
    public final AtomicLong rawWebBytes = new AtomicLong(0);
    public final AtomicLong compressedWebBytes = new AtomicLong(0);

    public final AtomicInteger imagesUploaded = new AtomicInteger(0);
    public final AtomicInteger imagesSkipped = new AtomicInteger(0);
    public final AtomicLong imageBytes = new AtomicLong(0);

    public final AtomicInteger sitemapsUploaded = new AtomicInteger(0);
    public final AtomicInteger orphansSwept = new AtomicInteger(0);
}

/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

/**
 * Aggregated result counts from a single Jautodoc processing run.
 */
public final class JautodocResult {

    /** Number of files considered, including failures and skips. */
    private final int processedCount;

    /** Number of changed files successfully written. */
    private final int modifiedCount;

    /** Number of files successfully processed (written back if changed). */
    private final int successCount;

    /** Number of files that could not be processed or written. */
    private final int failCount;

    /** Number of files skipped by processing rules. */
    private final int skippedCount;

    /** Number of files skipped because they were read-only. */
    private final int readOnlyCount;

    /**
     * Instantiates a result without modification information. The modified count is zero because the legacy arguments
     * do not distinguish changed files from unchanged files.
     *
     * @param successCount
     *            the success count
     * @param failCount
     *            the fail count
     * @param skippedCount
     *            the skipped count
     * @param readOnlyCount
     *            the read only count
     */
    public JautodocResult(final int successCount, final int failCount, final int skippedCount,
            final int readOnlyCount) {
        this(successCount + failCount + skippedCount + readOnlyCount, 0, successCount, failCount, skippedCount,
                readOnlyCount);
    }

    /**
     * Creates a result with separate processed, modified and successful counts.
     *
     * @param processedCount
     *            files considered, including failures and skips
     * @param modifiedCount
     *            changed files successfully written
     * @param successCount
     *            files successfully processed, including unchanged files
     * @param failCount
     *            files that failed processing or writing
     * @param skippedCount
     *            files skipped by processing rules
     * @param readOnlyCount
     *            files skipped because they were read-only
     */
    public JautodocResult(final int processedCount, final int modifiedCount, final int successCount,
            final int failCount, final int skippedCount, final int readOnlyCount) {
        this.processedCount = processedCount;
        this.modifiedCount = modifiedCount;
        this.successCount = successCount;
        this.failCount = failCount;
        this.skippedCount = skippedCount;
        this.readOnlyCount = readOnlyCount;
    }

    /**
     * @return the number of files considered, including failures and skips
     */
    public int getProcessedCount() {
        return this.processedCount;
    }

    /**
     * @return the number of changed files successfully written
     */
    public int getModifiedCount() {
        return this.modifiedCount;
    }

    /**
     * Gets the success count.
     *
     * @return the success count
     */
    public int getSuccessCount() {
        return this.successCount;
    }

    /**
     * Gets the fail count.
     *
     * @return the fail count
     */
    public int getFailCount() {
        return this.failCount;
    }

    /**
     * Gets the skipped count.
     *
     * @return the skipped count
     */
    public int getSkippedCount() {
        return this.skippedCount;
    }

    /**
     * Gets the read only count.
     *
     * @return the read only count
     */
    public int getReadOnlyCount() {
        return this.readOnlyCount;
    }
}

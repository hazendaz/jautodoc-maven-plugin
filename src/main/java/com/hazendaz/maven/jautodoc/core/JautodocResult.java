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

    /** Number of files considered, including failures and read-only files. */
    private final int processedCount;

    /** Number of changed files successfully written. */
    private final int modifiedCount;

    /** Number of files successfully processed (written back if changed). */
    private final int successCount;

    /** Number of files that could not be processed or written. */
    private final int failCount;

    /** Number of files skipped because they were read-only. */
    private final int readOnlyCount;

    /**
     * Creates a result with separate processed, modified and successful counts.
     *
     * @param processedCount
     *            files considered, including failures and read-only files
     * @param modifiedCount
     *            changed files successfully written
     * @param successCount
     *            files successfully processed, including unchanged files
     * @param failCount
     *            files that failed processing or writing
     * @param readOnlyCount
     *            files skipped because they were read-only
     */
    public JautodocResult(final int processedCount, final int modifiedCount, final int successCount,
            final int failCount, final int readOnlyCount) {
        this.processedCount = processedCount;
        this.modifiedCount = modifiedCount;
        this.successCount = successCount;
        this.failCount = failCount;
        this.readOnlyCount = readOnlyCount;
    }

    /**
     * Gets the processed count.
     *
     * @return the number of files considered, including failures and read-only files
     */
    public int getProcessedCount() {
        return this.processedCount;
    }

    /**
     * Gets the modified count.
     *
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
     * Gets the read only count.
     *
     * @return the read only count
     */
    public int getReadOnlyCount() {
        return this.readOnlyCount;
    }
}

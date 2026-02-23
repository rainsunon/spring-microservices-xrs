package com.xrs.parking.gateway.reporting.worker.job.step;

/**
 * Lightweight callback interface for long-running exports.
 *
 * <p>
 * All methods are default no-ops — implement only what you need.
 * Implementations must be thread-safe <b>if</b> used across threads; the
 * {@link com.xrs.parking.gateway.reporting.worker.job.ReportExportJob.ExportTasklet}
 * calls listeners from a single thread by default.
 * </p>
 */
public interface ProgressListener {

    /** Called once, before writing starts. */
    default void onStart() {
    }

    /**
     * Called for each row written (may be throttled by caller).
     *
     * @param rowIndex 1-based row number (header not counted)
     */
    default void onRow(long rowIndex) {
    }

    /**
     * Called when the writer flushes buffered data (useful for UI progress bars).
     *
     * @param rowIndex number of rows flushed so far
     */
    default void onFlush(long rowIndex) {
    }

    /**
     * Called when writing completes successfully.
     *
     * @param totalRows    number of rows written (excluding header)
     * @param bytesWritten number of bytes written to the target sink
     */
    default void onComplete(long totalRows, long bytesWritten) {
    }

    /**
     * Called if the export fails with an exception.
     * Implementations should avoid throwing from this method.
     */
    default void onError(Throwable error, long rowsWritten, long bytesWritten) {
    }

    /**
     * Optional cancellation hook checked periodically by the writer.
     * Return {@code false} to request an early stop (writer will throw an
     * {@link java.lang.InterruptedException}).
     */
    default boolean shouldContinue() {
        return true;
    }

    /** No-op listener. */
    ProgressListener NOOP = new ProgressListener() {
    };
}

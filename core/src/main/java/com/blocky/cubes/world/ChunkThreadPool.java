package com.blocky.cubes.world;

import com.badlogic.gdx.Gdx;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread pool for building chunk meshes in parallel.
 * 
 * Uses a fixed thread pool sized to the number of available CPU cores (minus one for the main thread).
 * Tasks are submitted and results are polled on the main thread for GPU upload.
 */
public class ChunkThreadPool {
    
    private final ExecutorService executor;
    private final ConcurrentLinkedQueue<Future<ChunkBuildTask.Result>> pendingResults;
    private final ConcurrentLinkedQueue<ChunkBuildTask.Result> completedResults;
    private final AtomicInteger activeTaskCount;
    private final int threadCount;
    
    // Statistics
    private volatile long totalBuildTimeNanos = 0;
    private volatile int totalBuildsCompleted = 0;
    
    public ChunkThreadPool() {
        // Use available processors minus 1 (leave one for main thread), minimum 1
        int processors = Runtime.getRuntime().availableProcessors();
        this.threadCount = Math.max(1, processors - 1);
        
        // Create thread pool with named threads
        ThreadFactory threadFactory = new ThreadFactory() {
            private final AtomicInteger threadNumber = new AtomicInteger(1);
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "ChunkBuilder-" + threadNumber.getAndIncrement());
                t.setDaemon(true); // Don't prevent JVM shutdown
                t.setPriority(Thread.NORM_PRIORITY - 1); // Slightly lower priority than main thread
                return t;
            }
        };
        
        this.executor = Executors.newFixedThreadPool(threadCount, threadFactory);
        this.pendingResults = new ConcurrentLinkedQueue<>();
        this.completedResults = new ConcurrentLinkedQueue<>();
        this.activeTaskCount = new AtomicInteger(0);
        
        Gdx.app.log("ChunkThreadPool", "Created with " + threadCount + " worker threads");
    }
    
    /**
     * Submit a chunk build task for background processing.
     */
    public void submitTask(ChunkBuildTask task) {
        activeTaskCount.incrementAndGet();
        Future<ChunkBuildTask.Result> future = executor.submit(() -> {
            try {
                return task.call();
            } finally {
                activeTaskCount.decrementAndGet();
            }
        });
        pendingResults.add(future);
    }
    
    /**
     * Submit a generic runnable task for background processing.
     * Used for terrain generation and other non-mesh tasks.
     */
    public void submitTask(Runnable task) {
        activeTaskCount.incrementAndGet();
        executor.submit(() -> {
            try {
                task.run();
            } finally {
                activeTaskCount.decrementAndGet();
            }
        });
    }
    
    /**
     * Poll for completed results. Call this from the main thread.
     * Moves completed futures to the completed results queue.
     * 
     * @param maxResults Maximum number of results to process this frame
     * @return Number of results ready for processing
     */
    public int pollCompletedTasks(int maxResults) {
        int processed = 0;
        
        // Check pending futures
        Future<ChunkBuildTask.Result> future;
        while (processed < maxResults && (future = pendingResults.peek()) != null) {
            if (future.isDone()) {
                pendingResults.poll(); // Remove from queue
                try {
                    ChunkBuildTask.Result result = future.get();
                    if (result != null) {
                        completedResults.add(result);
                        totalBuildTimeNanos += result.buildTimeNanos;
                        totalBuildsCompleted++;
                        processed++;
                    }
                } catch (InterruptedException | ExecutionException e) {
                    Gdx.app.error("ChunkThreadPool", "Error getting build result: " + e.getMessage());
                }
            } else {
                break; // Future not done yet, stop polling
            }
        }
        
        return processed;
    }
    
    /**
     * Get the next completed result for GPU upload.
     * @return Result or null if none available
     */
    public ChunkBuildTask.Result getNextResult() {
        return completedResults.poll();
    }
    
    /**
     * Check if there are completed results waiting.
     */
    public boolean hasCompletedResults() {
        return !completedResults.isEmpty();
    }
    
    /**
     * Get the number of tasks currently being processed.
     */
    public int getActiveTaskCount() {
        return activeTaskCount.get();
    }
    
    /**
     * Get the number of pending futures (submitted but not yet polled).
     */
    public int getPendingCount() {
        return pendingResults.size();
    }
    
    /**
     * Get the number of completed results waiting for GPU upload.
     */
    public int getCompletedCount() {
        return completedResults.size();
    }
    
    /**
     * Get the number of worker threads.
     */
    public int getThreadCount() {
        return threadCount;
    }
    
    /**
     * Get average build time in milliseconds.
     */
    public float getAverageBuildTimeMs() {
        if (totalBuildsCompleted == 0) return 0;
        return (totalBuildTimeNanos / totalBuildsCompleted) / 1_000_000f;
    }
    
    /**
     * Shutdown the thread pool.
     */
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        pendingResults.clear();
        completedResults.clear();
        
        Gdx.app.log("ChunkThreadPool", "Shutdown complete. Built " + totalBuildsCompleted + 
                    " chunks, avg time: " + String.format("%.2f", getAverageBuildTimeMs()) + "ms");
    }
}

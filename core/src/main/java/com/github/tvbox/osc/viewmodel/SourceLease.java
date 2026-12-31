package com.github.tvbox.osc.viewmodel;

import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 同源 spider 调用的租约登记：取消/超时只是调用方不等了，spider 线程
 * 可能不理中断继续跑（僵尸）。租约 future 只在内层调用真终止时完成，
 * 调度器在租约未释放前不放行同源下一个任务，同一 spider 实例不并发。
 * 纯 Java 无 Android 依赖，可直接单测。
 */
final class SourceLease {
    private final ConcurrentHashMap<String, Set<CompletableFuture<?>>> held =
            new ConcurrentHashMap<>();
    // 每个调度器实例都要收到释放通知：只绑一个监听时，其他实例的
    // 工人等在 lock.wait() 上永远醒不来，被租约挡住的任务永不放行。
    private final List<Runnable> onReleaseListeners = new CopyOnWriteArrayList<>();

    void addOnRelease(Runnable onRelease) {
        if (onRelease != null) onReleaseListeners.add(onRelease);
    }

    /** 登记一份租约；future 完成（真终止）时自动注销并通知。 */
    void register(String sourceKey, CompletableFuture<?> lease) {
        if (sourceKey == null || lease == null) return;
        held.computeIfAbsent(sourceKey, key -> ConcurrentHashMap.newKeySet()).add(lease);
        lease.whenComplete((result, error) -> {
            Set<CompletableFuture<?>> leases = held.get(sourceKey);
            if (leases != null) {
                leases.remove(lease);
                if (leases.isEmpty()) held.remove(sourceKey, leases);
            }
            for (Runnable listener : onReleaseListeners) listener.run();
        });
        // 登记前就已完成的租约 whenComplete 也会立刻回调，上面已注销。
    }

    boolean isHeld(String sourceKey) {
        if (sourceKey == null) return false;
        Set<CompletableFuture<?>> leases = held.get(sourceKey);
        if (leases == null) return false;
        for (CompletableFuture<?> lease : leases) {
            if (!lease.isDone()) return true;
        }
        return false;
    }

    /**
     * 在独立单线程上跑一次 spider 调用并登记租约。返回的 Future：
     * get 语义与普通 Future 一致；cancel(true) 只中断内层线程，
     * 不完成租约——僵尸真停了租约才释放。内层还没开始就被取消时
     * 调用不会跑，直接完成租约免得白占串行位。
     */
    Future<String> submit(String sourceKey, Callable<String> call) {
        CompletableFuture<String> lease = new CompletableFuture<>();
        register(sourceKey, lease);
        ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "spider-call");
            thread.setDaemon(true);
            return thread;
        });
        // 0=未开始 1=已运行 2=开始前被取消。不能靠 inner.isDone() 判断
        // 是否真停：FutureTask.cancel(true) 后 isDone() 立刻为 true，
        // 哪怕内层线程不理中断还在跑（僵尸），那样租约会被误释放。
        AtomicInteger runState = new AtomicInteger(0);
        Future<?> inner;
        try {
            inner = executor.submit(() -> {
                if (!runState.compareAndSet(0, 1)) return;
                try {
                    lease.complete(call.call());
                } catch (Throwable th) {
                    lease.completeExceptionally(th);
                } finally {
                    executor.shutdown();
                }
            });
        } catch (Throwable th) {
            executor.shutdown();
            lease.completeExceptionally(th);
            return new LeaseFuture(lease, null, executor, runState);
        }
        return new LeaseFuture(lease, inner, executor, runState);
    }

    private static final class LeaseFuture implements Future<String> {
        private final CompletableFuture<String> lease;
        private final Future<?> inner;
        private final ExecutorService executor;
        private final AtomicInteger runState;

        LeaseFuture(CompletableFuture<String> lease, Future<?> inner,
                    ExecutorService executor, AtomicInteger runState) {
            this.lease = lease;
            this.inner = inner;
            this.executor = executor;
            this.runState = runState;
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            if (inner == null) return false;
            boolean cancelled = inner.cancel(mayInterruptIfRunning);
            if (cancelled && runState.compareAndSet(0, 2)) {
                // 还没开始就被取消：调用不会跑了，租约直接释放。
                // 已运行（runState=1）时哪怕 inner.isDone() 为 true，
                // 内层可能还在跑，租约继续占着直到它真终止。
                executor.shutdown();
                lease.completeExceptionally(
                        new java.util.concurrent.CancellationException());
            }
            return cancelled;
        }

        @Override
        public boolean isCancelled() {
            return lease.isCancelled();
        }

        @Override
        public boolean isDone() {
            return lease.isDone();
        }

        @Override
        public String get() throws InterruptedException, ExecutionException {
            return lease.get();
        }

        @Override
        public String get(long timeout, TimeUnit unit)
                throws InterruptedException, ExecutionException, TimeoutException {
            return lease.get(timeout, unit);
        }
    }
}

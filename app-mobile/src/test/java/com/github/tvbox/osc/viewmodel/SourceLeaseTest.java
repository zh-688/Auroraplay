package com.github.tvbox.osc.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

/** 同源租约：取消/超时后僵尸没真停，串行位不释放。 */
public class SourceLeaseTest {

    @Test
    public void zombieKeepsLeaseAfterCancelUntilCallReallyEnds() throws Exception {
        SourceLease lease = new SourceLease();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<String> call = lease.submit("zombie-src", () -> {
            started.countDown();
            // 不理中断的僵尸：被 interrupt 后继续等。
            boolean done = false;
            while (!done) {
                try {
                    release.await();
                    done = true;
                } catch (InterruptedException ignored) {
                }
            }
            return "late";
        });
        assertTrue(started.await(2, TimeUnit.SECONDS));
        call.cancel(true);
        Thread.sleep(100);
        assertTrue("僵尸未停时租约必须占着", lease.isHeld("zombie-src"));
        release.countDown();
        assertEquals("late", call.get(2, TimeUnit.SECONDS));
        assertFalse("真终止后租约释放", lease.isHeld("zombie-src"));
    }

    @Test
    public void normalCallReleasesLease() throws Exception {
        SourceLease lease = new SourceLease();
        Future<String> call = lease.submit("ok-src", () -> "done");
        assertEquals("done", call.get(2, TimeUnit.SECONDS));
        assertFalse(lease.isHeld("ok-src"));
    }

    @Test
    public void schedulerBlocksSameSourceUntilLeaseReleased() throws Exception {
        String key = "lease-block-" + System.nanoTime();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<String> zombie = SourceViewModel.submitSpiderCall(key, () -> {
            started.countDown();
            boolean done = false;
            while (!done) {
                try {
                    release.await();
                    done = true;
                } catch (InterruptedException ignored) {
                }
            }
            return "late";
        });
        // 必须等僵尸真开跑再取消：还没开始就取消时调用不会跑，
        // 租约直接释放是正确行为，同源任务本就该放行。
        assertTrue(started.await(2, TimeUnit.SECONDS));
        zombie.cancel(true);
        SourceViewModel.SourceScheduler scheduler = new SourceViewModel.SourceScheduler();
        AtomicBoolean ran = new AtomicBoolean();
        CountDownLatch ranLatch = new CountDownLatch(1);
        scheduler.submit(key, SourceViewModel.PRIORITY_NORMAL, () -> {
            ran.set(true);
            ranLatch.countDown();
        });
        Thread.sleep(300);
        assertFalse("租约未释放时同源任务不许跑", ran.get());
        release.countDown();
        assertTrue("租约释放后同源任务放行", ranLatch.await(2, TimeUnit.SECONDS));
    }

    @Test
    public void queueCapDropsOldestNonHighTask() throws Exception {
        String key = "queue-cap-" + System.nanoTime();
        CountDownLatch release = new CountDownLatch(1);
        // 租约占住串行位，后续同源任务只能排队。
        Future<String> zombie = SourceViewModel.submitSpiderCall(key, () -> {
            release.await();
            return "late";
        });
        SourceViewModel.SourceScheduler scheduler = new SourceViewModel.SourceScheduler();
        AtomicInteger dropped = new AtomicInteger();
        int total = SourceViewModel.SourceScheduler.MAX_QUEUED_PER_SOURCE + 3;
        for (int i = 0; i < total; i++) {
            scheduler.submit(key, SourceViewModel.PRIORITY_LOW, () -> {
            }, dropped::incrementAndGet);
        }
        assertEquals(SourceViewModel.SourceScheduler.MAX_QUEUED_PER_SOURCE,
                scheduler.queuedCount(key));
        assertEquals(3, dropped.get());
        release.countDown();
        zombie.get(2, TimeUnit.SECONDS);
    }
}

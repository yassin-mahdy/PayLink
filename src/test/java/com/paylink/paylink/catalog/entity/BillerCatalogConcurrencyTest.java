package com.paylink.paylink.catalog.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class BillerCatalogConcurrencyTest {

    private static final int THREADS = 32;

    private static BillerService biller(String code) {
        return new BillerService(code, BigDecimal.ONE, BigDecimal.TEN);
    }

    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            ready.await();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void onlyOneThreadCanAddTheSameCode() throws Exception {
        BillerCatalog catalog = new BillerCatalog();
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> {
                try {
                    catalog.add(biller("ELECTROCO"));
                    return true;
                } catch (IllegalArgumentException e) {
                    return false;
                }
            });
        }

        List<Boolean> results = runTogether(tasks);

        assertThat(results.stream().filter(added -> added).count()).isEqualTo(1);
        assertThat(catalog.activeBillers()).hasSize(1);
    }

    @Test
    void allDifferentCodesAddedTogetherAreKept() throws Exception {
        BillerCatalog catalog = new BillerCatalog();
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            String code = "BILLER-" + i;
            tasks.add(() -> {
                catalog.add(biller(code));
                return true;
            });
        }

        runTogether(tasks);

        assertThat(catalog.activeBillers()).hasSize(THREADS);
    }

    @Test
    void requiredFieldsAddedTogetherAreAllKept() throws Exception {
        BillerService biller = biller("ELECTROCO");
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            String field = "field" + i;
            tasks.add(() -> {
                biller.requireField(field);
                return true;
            });
        }

        runTogether(tasks);

        assertThat(biller.missingFields(Map.of())).hasSize(THREADS);
    }
}
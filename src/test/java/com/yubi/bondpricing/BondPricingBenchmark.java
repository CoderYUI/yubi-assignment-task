package com.yubi.bondpricing;

import com.yubi.bondpricing.domain.Bond;
import com.yubi.bondpricing.domain.CouponFrequency;
import com.yubi.bondpricing.domain.DayCountConvention;
import com.yubi.bondpricing.service.CashFlowScheduleGenerator;
import com.yubi.bondpricing.service.DiscountingEngine;
import com.yubi.bondpricing.service.daycount.DayCountFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

public class BondPricingBenchmark {

    public static void main(String[] args) {
        var dayCountFactory = new DayCountFactory();
        var scheduleGen = new CashFlowScheduleGenerator(dayCountFactory);
        var engine = new DiscountingEngine(scheduleGen, dayCountFactory);

        int count = 10_000;
        List<Bond> bonds = IntStream.range(0, count)
                .mapToObj(i -> new Bond(
                        "B-" + i,
                        LocalDate.of(2025, 1, 15),
                        LocalDate.of(2030 + (i % 10), 1, 15),
                        new BigDecimal("1000.00"),
                        new BigDecimal("0.05").add(BigDecimal.valueOf((i % 50) * 0.001)),
                        CouponFrequency.SEMI_ANNUAL,
                        DayCountConvention.THIRTY_360
                ))
                .toList();

        BigDecimal yield = new BigDecimal("0.055");

        // JIT warmup (consume result to prevent dead-code elimination)
        BigDecimal warmupSum = BigDecimal.ZERO;
        for (int i = 0; i < 1000; i++) {
            warmupSum = warmupSum.add(engine.price(bonds.get(i), yield, bonds.get(i).issueDate()).cleanPrice());
        }

        // Sequential benchmark
        long[] seqLatenciesNs = new long[count];
        BigDecimal seqChecksum = BigDecimal.ZERO;
        long seqStart = System.nanoTime();
        for (int i = 0; i < count; i++) {
            long t0 = System.nanoTime();
            BigDecimal price = engine.price(bonds.get(i), yield, bonds.get(i).issueDate()).cleanPrice();
            seqLatenciesNs[i] = System.nanoTime() - t0;
            seqChecksum = seqChecksum.add(price);
        }
        long seqTotalMs = (System.nanoTime() - seqStart) / 1_000_000;
        printStats("Sequential (10,000 bonds)", seqLatenciesNs, seqTotalMs, count, seqChecksum);

        // Parallel benchmark (ForkJoinPool commonPool)
        long[] parLatenciesNs = new long[count];
        BigDecimal[] parPrices = new BigDecimal[count];
        long parStart = System.nanoTime();
        IntStream.range(0, count).parallel().forEach(i -> {
            long t0 = System.nanoTime();
            parPrices[i] = engine.price(bonds.get(i), yield, bonds.get(i).issueDate()).cleanPrice();
            parLatenciesNs[i] = System.nanoTime() - t0;
        });
        long parTotalMs = (System.nanoTime() - parStart) / 1_000_000;
        BigDecimal parChecksum = Arrays.stream(parPrices).reduce(BigDecimal.ZERO, BigDecimal::add);
        printStats("Parallel (10,000 bonds)", parLatenciesNs, parTotalMs, count, parChecksum);

        if (seqChecksum.compareTo(parChecksum) != 0 || warmupSum.signum() <= 0) {
            throw new IllegalStateException("Checksum mismatch between sequential and parallel runs");
        }
    }

    private static void printStats(String label, long[] latenciesNs, long totalMs, int count, BigDecimal checksum) {
        Arrays.sort(latenciesNs);
        double p50Us = latenciesNs[(int) (count * 0.50)] / 1_000.0;
        double p95Us = latenciesNs[(int) (count * 0.95)] / 1_000.0;
        double p99Us = latenciesNs[(int) (count * 0.99)] / 1_000.0;
        double throughput = totalMs > 0 ? (count * 1000.0) / totalMs : count;

        System.out.printf("=== %s ===%n", label);
        System.out.printf("Total time : %d ms%n", totalMs);
        System.out.printf("Throughput : %.0f bonds/sec%n", throughput);
        System.out.printf("Latency    : p50=%.1f us | p95=%.1f us | p99=%.1f us%n", p50Us, p95Us, p99Us);
        System.out.printf("Checksum   : %s%n%n", checksum.toPlainString());
    }
}
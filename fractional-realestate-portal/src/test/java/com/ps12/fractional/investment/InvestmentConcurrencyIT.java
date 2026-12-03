package com.ps12.fractional.investment;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Fixture-dependent Testcontainers test. Activate and wire the seeded Property 2 fixture
 * after M1 Phase 0 (schema/demo data) and S1 have been merged.
 */
@SpringBootTest @ActiveProfiles("test") @Testcontainers
@Disabled("Enable after shared schema, demo fixtures and test dependencies are merged")
class InvestmentConcurrencyIT {
 @Test void propertyTwoDoesNotOversell() throws Exception {
  int threads=10; CountDownLatch ready=new CountDownLatch(threads),start=new CountDownLatch(1);
  ExecutorService pool=Executors.newFixedThreadPool(threads);
  AtomicInteger success=new AtomicInteger(),insufficient=new AtomicInteger();
  for(int i=0;i<threads;i++)pool.submit(()->{ready.countDown();try{start.await();
   // Call InvestmentService.invest using a distinct seeded investor and unique key here.
   // Increment success on return; increment insufficient only for ErrorCode.INSUFFICIENT_UNITS.
  }catch(InterruptedException e){Thread.currentThread().interrupt();}});
  assertTrue(ready.await(10,TimeUnit.SECONDS));start.countDown();pool.shutdown();
  assertTrue(pool.awaitTermination(30,TimeUnit.SECONDS));
  // Once wired to the real DB fixture, assert success=2, insufficient=8, sold=total, status=FUNDED.
  assertEquals(10,success.get()+insufficient.get());
 }
}

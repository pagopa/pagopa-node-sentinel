package it.gov.pagopa.node.sentinel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.ConcurrencyLimit.ThrottlePolicy;

class ResilienceConfigTest {

  private AnnotationConfigApplicationContext context;
  private LimitedService service;

  @BeforeEach
  void setUp() {
    context = new AnnotationConfigApplicationContext(ResilienceConfig.class, LimitedService.class);
    service = context.getBean(LimitedService.class);
  }

  @AfterEach
  void tearDown() {
    service.release();
    context.close();
  }

  @Test
  void shouldServeSequentialCallsWithinLimit_OK() {
    service.release();

    assertEquals("done", service.call());
    assertEquals("done", service.call());
  }

  @Test
  void shouldRejectConcurrentCallOverLimit_KO() throws Exception {
    CompletableFuture<String> first = CompletableFuture.supplyAsync(service::call);
    assertTrue(service.awaitEntered());

    assertThrows(InvocationRejectedException.class, service::call);

    service.release();
    assertEquals("done", first.get(5, TimeUnit.SECONDS));
  }

  /** Accessed through its proxy: state is reached through methods, never through fields. */
  static class LimitedService {

    private final CountDownLatch entered = new CountDownLatch(1);
    private final CountDownLatch released = new CountDownLatch(1);

    @ConcurrencyLimit(limit = 1, policy = ThrottlePolicy.REJECT)
    public String call() {
      entered.countDown();
      try {
        released.await(5, TimeUnit.SECONDS);
      } catch (InterruptedException _) {
        Thread.currentThread().interrupt();
      }
      return "done";
    }

    public boolean awaitEntered() throws InterruptedException {
      return entered.await(5, TimeUnit.SECONDS);
    }

    public void release() {
      released.countDown();
    }
  }
}



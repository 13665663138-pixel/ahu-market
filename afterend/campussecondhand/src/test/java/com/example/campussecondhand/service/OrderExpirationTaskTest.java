package com.example.campussecondhand.service;

import com.example.campussecondhand.entity.Order;
import com.example.campussecondhand.repository.OrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.time.*;
import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderExpirationTaskTest {
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderService service = mock(OrderService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-26T04:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final OrderExpirationPolicy policy = new OrderExpirationPolicy(30, true);

    @Test void scanUsesServerTimeAndContinuesPastOneFailedOrder() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 11, 26, 11, 30);
        when(orders.findExpiredUnpaidIds(cutoff, 0, 100)).thenReturn(List.of(1L, 2L));
        when(service.expireUnpaidOrder(1L, cutoff)).thenThrow(new IllegalStateException("test-only failure"));
        new OrderExpirationTask(orders, service, policy, clock).expireOrders();
        verify(service).expireUnpaidOrder(2L, cutoff);
        new OrderExpirationTask(orders, service, policy, clock).expireOrders();
        verify(service, times(2)).expireUnpaidOrder(1L, cutoff);
    }

    @Test void fullBatchUsesIdSeekAndFixedCutoffForNextBatch() {
        var cutoff = policy.cutoff(LocalDateTime.now(clock));
        when(orders.findExpiredUnpaidIds(cutoff, 0, 100)).thenReturn(LongStream.rangeClosed(1, 100).boxed().toList());
        when(orders.findExpiredUnpaidIds(cutoff, 100, 100)).thenReturn(List.of(101L));
        new OrderExpirationTask(orders, service, policy, clock).expireOrders();
        verify(service).expireUnpaidOrder(101L, cutoff);
        verify(service, times(101)).expireUnpaidOrder(anyLong(), eq(cutoff));
        verify(orders, times(2)).findExpiredUnpaidIds(eq(cutoff), anyLong(), eq(100));
    }

    @Test void deadlineConfigurationCanChangeOrDisableDisplayedTimeout() {
        var order = new Order(); order.setStatus(0); order.setCreatedTime(LocalDateTime.now(clock));
        assertEquals(order.getCreatedTime().plusMinutes(30), policy.deadline(order));
        assertEquals(order.getCreatedTime().plusMinutes(10), new OrderExpirationPolicy(10, true).deadline(order));
        assertNull(new OrderExpirationPolicy(30, false).deadline(order));
        assertThrows(IllegalArgumentException.class, () -> new OrderExpirationPolicy(0, true));
        order.setPaidTime(LocalDateTime.now(clock));
        assertNull(policy.deadline(order));
    }

    private ApplicationContextRunner context() {
        return new ApplicationContextRunner().withBean(OrderRepository.class, () -> orders)
                .withBean(OrderService.class, () -> service)
                .withUserConfiguration(OrderExpirationPolicy.class, OrderExpirationTask.class);
    }

    @Test void enabledTaskActuallyRunsOnSchedulerWithoutManualInvocation() {
        context().withPropertyValues("app.orders.expiration-enabled=true", "app.orders.expiration-scan-ms=20")
                .run(ctx -> {
                    assertNull(ctx.getStartupFailure());
                    verify(orders, timeout(5000).atLeastOnce()).findExpiredUnpaidIds(any(LocalDateTime.class), eq(0L), eq(100));
                });
    }

    @Test void disabledTaskIsNotRegisteredAndDoesNotScan() {
        context().withPropertyValues("app.orders.expiration-enabled=false").run(ctx -> {
            assertNull(ctx.getStartupFailure());
            assertTrue(ctx.getBeansOfType(OrderExpirationTask.class).isEmpty());
            verifyNoInteractions(orders, service);
        });
    }
}

package com.example.campussecondhand.service;

import com.example.campussecondhand.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.orders.expiration-enabled", havingValue = "true", matchIfMissing = true)
public class OrderExpirationTask {
    private static final Logger log = LoggerFactory.getLogger(OrderExpirationTask.class);
    private final OrderRepository orders;
    private final OrderService service;
    private final OrderExpirationPolicy policy;
    private final Clock clock;

    @Autowired
    public OrderExpirationTask(OrderRepository orders, OrderService service, OrderExpirationPolicy policy) {
        this(orders, service, policy, Clock.systemDefaultZone());
    }

    public OrderExpirationTask(OrderRepository orders, OrderService service, OrderExpirationPolicy policy, Clock clock) {
        this.orders = orders; this.service = service; this.policy = policy; this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.orders.expiration-scan-ms:60000}",
               initialDelayString = "${app.orders.expiration-scan-ms:60000}")
    public void expireOrders() {
        LocalDateTime cutoff = policy.cutoff(LocalDateTime.now(clock));
        long afterId = 0;
        while (true) {
            // Seek through bounded batches, avoiding OFFSET skips after cancellations.
            var ids = orders.findExpiredUnpaidIds(cutoff, afterId, 100);
            if (ids.isEmpty()) return;
            for (Long id : ids) {
                try {
                    // A separate proxied transaction for each order; failures do not roll back other orders.
                    if (service.expireUnpaidOrder(id, cutoff)) log.info("Unpaid order {} expired", id);
                } catch (RuntimeException e) {
                    log.warn("Could not expire order {}; will retry on the next scan ({})", id, e.getClass().getSimpleName());
                }
            }
            afterId = ids.get(ids.size() - 1);
            if (ids.size() < 100) return;
        }
    }
}

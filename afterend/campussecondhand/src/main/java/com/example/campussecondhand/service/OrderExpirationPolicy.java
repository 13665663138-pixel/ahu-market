package com.example.campussecondhand.service;

import com.example.campussecondhand.entity.Order;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.LocalDateTime;

@Component
public class OrderExpirationPolicy {
    private final long timeoutMinutes;
    private final boolean enabled;

    public OrderExpirationPolicy(@Value("${app.orders.unpaid-timeout-minutes:30}") long timeoutMinutes,
                                 @Value("${app.orders.expiration-enabled:true}") boolean enabled) {
        if (timeoutMinutes <= 0) throw new IllegalArgumentException("Order timeout must be positive");
        Math.multiplyExact(timeoutMinutes, 60);
        this.timeoutMinutes = timeoutMinutes;
        this.enabled = enabled;
    }

    public LocalDateTime cutoff(LocalDateTime now) { return now.minusMinutes(timeoutMinutes); }

    public LocalDateTime deadline(Order order) {
        return enabled && OrderService.isUnpaid(order) && order.getCreatedTime() != null
                ? order.getCreatedTime().plusMinutes(timeoutMinutes) : null;
    }
}

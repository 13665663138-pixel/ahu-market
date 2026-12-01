package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.example.campussecondhand.entity.Order;
import com.example.campussecondhand.entity.Product;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.exception.OrderOperationException;
import com.example.campussecondhand.repository.OrderRepository;
import com.example.campussecondhand.repository.ProductRepository;
import com.example.campussecondhand.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final ProductRepository products;
    private final UserRepository users;

    public OrderService(OrderRepository orders, ProductRepository products, UserRepository users) {
        this.orders = orders;
        this.products = products;
        this.users = users;
    }

    @Transactional
    public Order create(User buyer, Long productId) {
        requireActive(buyer);
        if (productId == null || productId <= 0) {
            throw new OrderOperationException(400, "商品ID无效");
        }
        Product product = products.findByIdForUpdate(productId);
        if (product == null) {
            throw new OrderOperationException(404, "商品不存在");
        }
        if (buyer.getId().equals(product.getUserId())) {
            throw new OrderOperationException(400, "不能购买自己发布的商品");
        }
        if (!Integer.valueOf(0).equals(product.getStatus())) {
            throw new OrderOperationException(409, "商品已下架或正在交易，请刷新列表");
        }
        if (product.getUserId() == null) {
            throw new OrderOperationException(409, "商品卖家信息不完整");
        }
        User seller = users.selectById(product.getUserId());
        if (!isActive(seller)) {
            throw new OrderOperationException(409, "卖家账号当前不可交易");
        }
        BigDecimal price = product.getPrice();
        try {
            if (price == null || price.signum() <= 0 || price.movePointRight(2).intValueExact() <= 0) {
                throw new OrderOperationException(400, "商品价格无效");
            }
        } catch (ArithmeticException e) {
            throw new OrderOperationException(400, "商品价格必须精确到分且在支持范围内");
        }
        if (!orders.findActiveForProductForUpdate(productId).isEmpty()) {
            throw new OrderOperationException(409, "该商品已有进行中的订单");
        }

        LocalDateTime now = LocalDateTime.now();
        // 32位订单号兼容微信支付 out_trade_no 的长度限制。
        Order order = new Order();
        order.setOrderNo(UUID.randomUUID().toString().replace("-", ""));
        order.setProductId(productId);
        order.setBuyerId(buyer.getId());
        order.setSellerId(seller.getId());
        order.setPrice(price);
        order.setStatus(0);
        order.setCreatedTime(now);
        order.setUpdatedTime(now);
        if (orders.insert(order) != 1) {
            throw new OrderOperationException(409, "下单失败，请刷新后重试");
        }
        // 交易中与已售出分开，待支付订单占用商品，但不会记录成交时间。
        int updated = products.update(null, new UpdateWrapper<Product>()
                .eq("id", productId).eq("status", 0)
                .set("status", 3).set("updated_time", now));
        if (updated != 1) {
            throw new OrderOperationException(409, "商品状态已变化，请刷新后重试");
        }
        return order;
    }

    @Transactional
    public Order changeStatus(User actor, Long orderId, Integer targetStatus) {
        requireActive(actor);
        if (targetStatus == null || targetStatus < 2 || targetStatus > 4) {
            throw new OrderOperationException(400, "仅支持交付、确认收货或取消，付款状态由支付服务确认");
        }
        Order snapshot = orders.selectById(orderId);
        if (snapshot == null) {
            throw new OrderOperationException(404, "订单不存在");
        }
        // 所有写入都先锁商品、再锁订单，避免下单与取消之间的锁顺序冲突。
        Product product = products.findByIdForUpdate(snapshot.getProductId());
        Order order = orders.findByIdForUpdate(orderId);
        if (order == null) {
            throw new OrderOperationException(404, "订单不存在");
        }
        boolean admin = Integer.valueOf(1).equals(actor.getRole());
        boolean buyer = actor.getId().equals(order.getBuyerId());
        boolean seller = actor.getId().equals(order.getSellerId());
        if (!admin && !buyer && !seller) {
            throw new OrderOperationException(403, "无权操作此订单");
        }
        if (targetStatus == 2 && !admin && !seller) {
            throw new OrderOperationException(403, "仅卖家可以确认交付");
        }
        if (targetStatus == 3 && !admin && !buyer) {
            throw new OrderOperationException(403, "仅买家可以确认收货");
        }
        if (targetStatus.equals(order.getStatus())) {
            return order;
        }
        int expectedStatus = targetStatus == 4 ? 0 : targetStatus - 1;
        if (!Integer.valueOf(expectedStatus).equals(order.getStatus())) {
            throw new OrderOperationException(409, targetStatus == 4
                    ? "仅待支付订单可以直接取消，已付款订单需要退款流程"
                    : "订单状态不支持此操作，请刷新后重试");
        }
        if (targetStatus == 4 && !isUnpaid(order)) {
            throw new OrderOperationException(409, "订单含付款记录，需要核实付款状态后处理");
        }
        LocalDateTime now = LocalDateTime.now();
        UpdateWrapper<Order> change = new UpdateWrapper<Order>()
                .eq("id", orderId).eq("status", expectedStatus)
                .set("status", targetStatus).set("updated_time", now);
        if (targetStatus == 3) {
            change.set("completed_time", now);
        }
        if (orders.update(null, change) != 1) {
            throw new OrderOperationException(409, "订单状态已变化，请刷新后重试");
        }
        if (targetStatus == 4 && product != null) releaseCancelledReservation(product, now);
        if (targetStatus == 3 && product != null) {
            int completedProductStatus = Integer.valueOf(2).equals(product.getStatus()) ? 2 : 1;
            int completed = products.update(null, new UpdateWrapper<Product>().eq("id", product.getId())
                    .set("status", completedProductStatus).set("sold_time", now).set("updated_time", now));
            if (completed != 1) {
                throw new OrderOperationException(409, "商品成交状态保存失败，请重试");
            }
        }
        order.setStatus(targetStatus);
        order.setUpdatedTime(now);
        if (targetStatus == 3) { order.setCompletedTime(now); }
        return order;
    }

    @Transactional
    public boolean expireUnpaidOrder(Long orderId, LocalDateTime cutoff) {
        if (cutoff == null) throw new IllegalArgumentException("Expiration cutoff is required");
        if (orderId == null || orderId <= 0) return false;
        Order snapshot = orders.selectById(orderId);
        if (snapshot == null) return false;
        // Preserve the product -> order lock order used by checkout and manual cancellation.
        Product product = products.findByIdForUpdate(snapshot.getProductId());
        Order order = orders.findByIdForUpdate(orderId);
        if (!isUnpaid(order) || order.getCreatedTime() == null || order.getCreatedTime().isAfter(cutoff)) return false;
        LocalDateTime now = LocalDateTime.now();
        int changed = orders.update(null, new UpdateWrapper<Order>().eq("id", orderId).eq("status", 0)
                .le("created_time", cutoff).isNull("paid_time")
                .and(q -> q.isNull("transaction_id").or().eq("transaction_id", ""))
                .set("status", 4).set("updated_time", now));
        if (changed != 1) return false;
        // Automatic processing only releases the explicit reservation state. Preserve legacy sold/hidden flags.
        if (product != null && Integer.valueOf(3).equals(product.getStatus())) releaseCancelledReservation(product, now);
        return true;
    }

    private void releaseCancelledReservation(Product product, LocalDateTime now) {
        // Manual cancellation retains compatibility with legacy pending orders marked sold.
        boolean reserved = Integer.valueOf(3).equals(product.getStatus()) || Integer.valueOf(1).equals(product.getStatus());
        if (reserved && orders.findActiveForProductForUpdate(product.getId()).isEmpty()) {
            int released = products.update(null, new UpdateWrapper<Product>().eq("id", product.getId())
                    .set("status", 0).set("sold_time", null).set("updated_time", now));
            if (released != 1) throw new OrderOperationException(409, "商品恢复失败，请重试");
        }
    }

    public static boolean isUnpaid(Order order) {
        return order != null && Integer.valueOf(0).equals(order.getStatus()) && order.getPaidTime() == null
                && (order.getTransactionId() == null || order.getTransactionId().isEmpty());
    }

    public static boolean isActive(User user) {
        return user != null && user.getId() != null
                && Integer.valueOf(1).equals(user.getStatus())
                && Integer.valueOf(0).equals(user.getDeleted());
    }

    private void requireActive(User user) {
        if (!isActive(user)) {
            throw new OrderOperationException(401, "请先登录或重新登录");
        }
    }
}

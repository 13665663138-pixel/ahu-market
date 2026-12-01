package com.example.campussecondhand.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.campussecondhand.common.ApiResponse;
import com.example.campussecondhand.entity.Order;
import com.example.campussecondhand.entity.Product;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.OrderRepository;
import com.example.campussecondhand.repository.ProductRepository;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.service.OrderService;
import com.example.campussecondhand.service.CurrentUserService;
import com.example.campussecondhand.service.OrderExpirationPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderService orderService;

    @Autowired
    private CurrentUserService currentUserService;

    @Autowired
    private OrderExpirationPolicy expirationPolicy;

    private Optional<User> getUserFromToken(String authHeader) {
        return currentUserService.find(authHeader);
    }

    @GetMapping("/my")
    public ResponseEntity<ApiResponse<?>> getMyOrders(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        Long userId = userOpt.get().getId();
        QueryWrapper<Order> wrapper = new QueryWrapper<>();
        wrapper.eq("buyer_id", userId).or().eq("seller_id", userId);
        List<Order> orders = orderRepository.selectList(wrapper);
        
        // 转换为前端期望的格式
        List<Map<String, Object>> orderList = new ArrayList<>();
        for (Order order : orders) {
            Map<String, Object> orderMap = new HashMap<>();
            orderMap.put("id", order.getId());
            orderMap.put("orderNo", order.getOrderNo());
            orderMap.put("isBuyer", userId.equals(order.getBuyerId()));
            orderMap.put("isSeller", userId.equals(order.getSellerId()));
            orderMap.put("productId", order.getProductId());
            
            // 获取商品信息
            Product product = productRepository.selectById(order.getProductId());
            if (product != null) {
                orderMap.put("productTitle", product.getTitle());
                orderMap.put("productImage", product.getImages() != null ? product.getImages() : "");
            } else {
                orderMap.put("productTitle", "商品已删除");
                orderMap.put("productImage", "");
            }
            
            orderMap.put("price", order.getPrice() == null ? "0.00" : order.getPrice().toPlainString());
            orderMap.put("status", order.getStatus());
            orderMap.put("createdAt", order.getCreatedTime() == null ? "" : order.getCreatedTime().toString());
            var deadline = expirationPolicy.deadline(order);
            orderMap.put("expiresAt", deadline == null ? "" : deadline.atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime().toString());
            orderMap.put("sellerId", order.getSellerId());
            
            // 获取卖家信息
            User seller = userRepository.selectById(order.getSellerId());
            orderMap.put("sellerName", seller != null ? seller.getUsername() : "未知卖家");
            
            orderList.add(orderMap);
        }
        
        return ResponseEntity.ok(ApiResponse.success("获取成功", orderList));
    }

    @GetMapping("/my/buyer")
    public ResponseEntity<ApiResponse<?>> getMyBuyerOrders(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        QueryWrapper<Order> wrapper = new QueryWrapper<>();
        wrapper.eq("buyer_id", userOpt.get().getId());
        List<Order> orders = orderRepository.selectList(wrapper);
        return ResponseEntity.ok(ApiResponse.success("获取成功", orders));
    }

    @GetMapping("/my/seller")
    public ResponseEntity<ApiResponse<?>> getMySellerOrders(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        QueryWrapper<Order> wrapper = new QueryWrapper<>();
        wrapper.eq("seller_id", userOpt.get().getId());
        List<Order> orders = orderRepository.selectList(wrapper);
        return ResponseEntity.ok(ApiResponse.success("获取成功", orders));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> getOrderById(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        Order order = orderRepository.selectById(id);
        if (order == null) {
            return ResponseEntity.ok(ApiResponse.error(404, "订单不存在"));
        }
        Long userId = userOpt.get().getId();
        if (!order.getBuyerId().equals(userId) && !order.getSellerId().equals(userId)) {
            return ResponseEntity.ok(ApiResponse.error(403, "无权访问此订单"));
        }
        return ResponseEntity.ok(ApiResponse.success("获取成功", order));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<?>> createOrder(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, Long> request) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        
        Long productId = request.get("productId");
        if (productId == null) {
            return ResponseEntity.ok(ApiResponse.error(400, "商品ID不能为空"));
        }
        
        Order order = orderService.create(userOpt.get(), productId);
        return ResponseEntity.ok(ApiResponse.success("订单已创建，等待支付", order));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> updateOrder(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id, 
            @RequestBody Order order) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        // 只接受状态操作，金额、参与人、商品及支付流水均由服务端维护。
        Order updated = orderService.changeStatus(userOpt.get(), id, order.getStatus());
        return ResponseEntity.ok(ApiResponse.success("更新成功", updated));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<?>> cancelOrder(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        return ResponseEntity.ok(ApiResponse.success("订单已取消", orderService.changeStatus(userOpt.get(), id, 4)));
    }

    @PutMapping("/{id}/deliver")
    public ResponseEntity<ApiResponse<?>> deliverOrder(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        return ResponseEntity.ok(ApiResponse.success("已确认交付", orderService.changeStatus(userOpt.get(), id, 2)));
    }

    @PutMapping("/{id}/confirm")
    public ResponseEntity<ApiResponse<?>> confirmOrder(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        return ResponseEntity.ok(ApiResponse.success("已确认收货", orderService.changeStatus(userOpt.get(), id, 3)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> deleteOrder(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        Order order = orderRepository.selectById(id);
        if (order == null) {
            return ResponseEntity.ok(ApiResponse.error(404, "订单不存在"));
        }
        Long userId = userOpt.get().getId();
        if (!order.getBuyerId().equals(userId) && !order.getSellerId().equals(userId)) {
            return ResponseEntity.ok(ApiResponse.error(403, "无权操作此订单"));
        }
        return ResponseEntity.ok(ApiResponse.error(400, "订单需保留交易记录，请使用取消订单"));
    }
}

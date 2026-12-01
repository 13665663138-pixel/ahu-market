package com.example.campussecondhand.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.campussecondhand.common.ApiResponse;
import com.example.campussecondhand.entity.Message;
import com.example.campussecondhand.entity.Order;
import com.example.campussecondhand.entity.Product;
import com.example.campussecondhand.repository.MessageRepository;
import com.example.campussecondhand.repository.OrderRepository;
import com.example.campussecondhand.repository.ProductRepository;
import com.example.campussecondhand.service.CurrentUserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/home")
public class HomeController {
    private final CurrentUserService currentUser;
    private final ProductRepository products;
    private final OrderRepository orders;
    private final MessageRepository messages;

    public HomeController(CurrentUserService currentUser, ProductRepository products,
                          OrderRepository orders, MessageRepository messages) {
        this.currentUser = currentUser;
        this.products = products;
        this.orders = orders;
        this.messages = messages;
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<?>> summary(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        var actor = currentUser.find(authorization);
        if (actor.isEmpty()) return ResponseEntity.ok(ApiResponse.error(401, "请先登录或重新登录"));
        Long id = actor.get().getId();
        // Personal counts always use the authenticated ID; client-supplied IDs are ignored.
        return ResponseEntity.ok(ApiResponse.success("获取成功", Map.of(
                "availableProducts", products.selectCount(new QueryWrapper<Product>().eq("status", 0).inSql("user_id","SELECT id FROM users WHERE status=1 AND deleted=0")),
                "tradingProducts", products.selectCount(new QueryWrapper<Product>().eq("status", 3)),
                "completedOrders", orders.selectCount(new QueryWrapper<Order>().eq("status", 3)),
                "myAvailableProducts", products.selectCount(new QueryWrapper<Product>().eq("status", 0).eq("user_id", id)),
                "myOngoingOrders", orders.selectCount(new QueryWrapper<Order>().in("status", 0, 1, 2)
                        .and(q -> q.eq("buyer_id", id).or().eq("seller_id", id))),
                "myCompletedOrders", orders.selectCount(new QueryWrapper<Order>().eq("status", 3)
                        .and(q -> q.eq("buyer_id", id).or().eq("seller_id", id))),
                "unreadMessages", messages.selectCount(new QueryWrapper<Message>().eq("receiver_id", id).eq("is_read", 0))
        )));
    }
}

package com.example.campussecondhand.controller;

import com.example.campussecondhand.common.ApiResponse;
import com.example.campussecondhand.entity.Message;
import com.example.campussecondhand.entity.Product;
import com.example.campussecondhand.entity.User;

import com.example.campussecondhand.service.MessageService;
import com.example.campussecondhand.service.ProductService;
import com.example.campussecondhand.service.CurrentUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/messages")
public class MessageController {

    @Autowired
    private MessageService messageService;

    @Autowired
    private ProductService productService;


    @Autowired
    private CurrentUserService currentUserService;

    @GetMapping("/received")
    public ResponseEntity<ApiResponse<?>> receivedMessages(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }
            List<Message> messages = messageService.findByReceiverId(userOpt.get().getId());
            return ResponseEntity.ok(ApiResponse.success("获取成功", messages));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(401, "无效的token"));
        }
    }

    @GetMapping("/sent")
    public ResponseEntity<ApiResponse<?>> sentMessages(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }
            List<Message> messages = messageService.findBySenderId(userOpt.get().getId());
            return ResponseEntity.ok(ApiResponse.success("获取成功", messages));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(401, "无效的token"));
        }
    }

    @GetMapping("/conversation/{otherUserId}")
    public ResponseEntity<ApiResponse<?>> conversation(
            @PathVariable Long otherUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }
            List<Message> messages = messageService.findConversation(userOpt.get().getId(), otherUserId);
            return ResponseEntity.ok(ApiResponse.success("获取成功", messages));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(401, "无效的token"));
        }
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<?>> unreadCount(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }
            int count = messageService.countUnread(userOpt.get().getId());
            return ResponseEntity.ok(ApiResponse.success("获取成功", Map.of("count", count)));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(401, "无效的token"));
        }
    }

    @PostMapping("/send")
    public ResponseEntity<ApiResponse<?>> send(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, Object> params) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }

            Message message = new Message();
            message.setSenderId(userOpt.get().getId());
            message.setReceiverId(Long.valueOf(params.get("receiverId").toString()));
            if (params.get("productId") != null) {
                message.setProductId(Long.valueOf(params.get("productId").toString()));
            }
            message.setContent((String) params.get("content"));

            Message sent = messageService.send(message);
            return ResponseEntity.ok(ApiResponse.success("发送成功", sent));
        } catch (com.example.campussecondhand.exception.OrderOperationException e) {
            return ResponseEntity.ok(ApiResponse.error(e.getCode(),e.getMessage()));
        } catch (NumberFormatException | ClassCastException | NullPointerException e) {
            return ResponseEntity.ok(ApiResponse.error(400,"请检查收件人和消息内容"));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "消息发送失败，请稍后重试"));
        }
    }

    @PutMapping("/read/{id}")
    public ResponseEntity<ApiResponse<?>> markAsRead(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }

            Message message = messageService.findById(id);
            if (message == null) {
                return ResponseEntity.ok(ApiResponse.error(404, "消息不存在"));
            }
            if (!userOpt.get().getId().equals(message.getReceiverId())) {
                return ResponseEntity.ok(ApiResponse.error(403, "只能标记自己收到的消息"));
            }
            boolean success = messageService.markAsRead(id, userOpt.get().getId());
            if (success) {
                return ResponseEntity.ok(ApiResponse.success("已标记为已读", null));
            }
            return ResponseEntity.ok(ApiResponse.error(404, "消息不存在"));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "操作失败"));
        }
    }

    @PutMapping("/read-all")
    public ResponseEntity<ApiResponse<?>> markAllAsRead(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }

            messageService.markAllAsRead(userOpt.get().getId());
            return ResponseEntity.ok(ApiResponse.success("已全部标记为已读", null));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "操作失败"));
        }
    }

    @DeleteMapping("/delete/{id}")
    public ResponseEntity<ApiResponse<?>> delete(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }

            Message message = messageService.findById(id);
            if (message == null) {
                return ResponseEntity.ok(ApiResponse.error(404, "消息不存在"));
            }
            Long userId = userOpt.get().getId();
            if (!message.getSenderId().equals(userId) && !message.getReceiverId().equals(userId)) {
                return ResponseEntity.ok(ApiResponse.error(403, "无权操作"));
            }

            int deleted = messageService.delete(id);
            if (deleted > 0) {
                return ResponseEntity.ok(ApiResponse.success("删除成功", null));
            }
            return ResponseEntity.ok(ApiResponse.error(404, "消息不存在"));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "删除失败"));
        }
    }
}

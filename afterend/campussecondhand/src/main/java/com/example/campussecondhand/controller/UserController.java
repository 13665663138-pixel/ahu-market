package com.example.campussecondhand.controller;

import com.example.campussecondhand.common.ApiResponse;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.service.CurrentUserService;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/user")
public class UserController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CurrentUserService currentUserService;

    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    private Optional<User> getUserFromToken(String token) {
        return currentUserService.find(token);
    }

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<?>> getProfile(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = getUserFromToken(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
            }

            User user = userOpt.get();
            return ResponseEntity.ok(ApiResponse.success("获取成功", Map.of(
                    "id", user.getId(),
                    "username", user.getUsername(),
                    "email", user.getEmail(),
                    "role", user.getRole() == null ? 0 : user.getRole(),
                    "phone", user.getPhone() != null ? user.getPhone() : "",
                    "avatar", user.getAvatar() != null ? user.getAvatar() : ""
            )));
        } catch (Exception e) {
            log.error("获取用户资料失败: ", e);
            return ResponseEntity.ok(ApiResponse.error(500, "获取资料失败"));
        }
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<?>> updateProfile(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, String> profileData) {
        try {
            Optional<User> userOpt = getUserFromToken(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
            }

            User user = userOpt.get();
            UpdateWrapper<User> changes = new UpdateWrapper<User>().eq("id", user.getId())
                    .eq("status", 1).eq("deleted", 0);
            if (profileData.containsKey("username")) {
                if (profileData.get("username") == null) {
                    return ResponseEntity.ok(ApiResponse.error(400, "用户名不能为空"));
                }
                String username = profileData.get("username").trim();
                if (username.isEmpty()) {
                    return ResponseEntity.ok(ApiResponse.error(400, "用户名不能为空"));
                }
                if (username.length() < 2 || username.length() > 20) {
                    return ResponseEntity.ok(ApiResponse.error(400, "用户名需要在2-20个字符之间"));
                }
                user.setUsername(username);
                changes.set("username", username);
            }

            if (profileData.containsKey("avatar")) {
                user.setAvatar(profileData.get("avatar"));
                changes.set("avatar", profileData.get("avatar"));
            }
            if (!profileData.containsKey("username") && !profileData.containsKey("avatar")) {
                return ResponseEntity.ok(ApiResponse.error(400, "没有可保存的资料"));
            }
            changes.set("updated_time", java.time.LocalDateTime.now());
            if (userRepository.update(null, changes) != 1) {
                return ResponseEntity.ok(ApiResponse.error(401, "账号状态已变化，请重新登录"));
            }

            return ResponseEntity.ok(ApiResponse.success("保存成功", Map.of(
                    "id", user.getId(),
                    "username", user.getUsername(),
                    "email", user.getEmail(),
                    "role", user.getRole() == null ? 0 : user.getRole(),
                    "phone", user.getPhone() != null ? user.getPhone() : "",
                    "avatar", user.getAvatar() != null ? user.getAvatar() : ""
            )));
        } catch (DuplicateKeyException e) {
            return ResponseEntity.ok(ApiResponse.error(409, "用户名已被使用"));
        } catch (Exception e) {
            log.error("更新用户资料失败: ", e);
            return ResponseEntity.ok(ApiResponse.error(500, "保存失败"));
        }
    }

    @GetMapping("/user/{id}")
    public ResponseEntity<ApiResponse<?>> getUserById(@PathVariable Long id) {
        try {
            User user = userRepository.selectById(id);
            if (user == null || !Integer.valueOf(1).equals(user.getStatus())
                    || !Integer.valueOf(0).equals(user.getDeleted())) {
                return ResponseEntity.ok(ApiResponse.error(404, "用户不存在"));
            }

            return ResponseEntity.ok(ApiResponse.success("获取成功", Map.of(
                    "id", user.getId(),
                    "username", user.getUsername(),
                    "avatar", user.getAvatar() != null ? user.getAvatar() : ""
            )));
        } catch (Exception e) {
            log.error("获取用户信息失败: ", e);
            return ResponseEntity.ok(ApiResponse.error(500, "获取失败"));
        }
    }
}

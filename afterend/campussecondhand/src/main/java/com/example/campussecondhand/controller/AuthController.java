package com.example.campussecondhand.controller;

import com.example.campussecondhand.common.ApiResponse;
import com.example.campussecondhand.dto.UserDTO;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.service.UserService;
import com.example.campussecondhand.service.OrderService;
import com.example.campussecondhand.service.PasswordResetService;
import com.example.campussecondhand.service.AuthAttemptLimiter;
import jakarta.servlet.http.HttpServletRequest;
import com.example.campussecondhand.util.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.validation.Valid;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private UserService userService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordResetService passwordResetService;

    @Autowired
    private AuthAttemptLimiter attemptLimiter;

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    // 登录

@PostMapping("/login")
public ResponseEntity<ApiResponse<?>> login(@RequestBody Map<String, String> credentials, HttpServletRequest request) {
    attemptLimiter.login(request.getRemoteAddr(), credentials.get("username"));
    try {
        String username = credentials.get("username");
        String password = credentials.get("password");

        // 检查用户名和密码是否为空
        if (username == null || username.isBlank()
                || password == null || password.isBlank()) {
            return ResponseEntity.ok(
                    ApiResponse.error(400, "用户名或密码不能为空")
            );
        }

        // 根据用户名查找用户
        Optional<User> userOpt = userService.findByUsername(username);

        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(
                    ApiResponse.error(401, "用户名或密码错误")
            );
        }

        User user = userOpt.get();

        // 检查账号状态
        if (!OrderService.isActive(user)) {
            return ResponseEntity.ok(
                    ApiResponse.error(403, "账号不可用")
            );
        }

        // 验证密码
        if (user.getPassword() == null
                || !passwordEncoder.matches(password, user.getPassword())) {
            return ResponseEntity.ok(
                    ApiResponse.error(401, "用户名或密码错误")
            );
        }

        // 生成 JWT

        String token = jwtUtil.generateToken(user);

        return ResponseEntity.ok(
                ApiResponse.success("登录成功", Map.of(
                        "token", token,
                        "user", user
                ))
        );

    } catch (Exception e) {
        log.error("登录失败", e);
        return ResponseEntity.ok(
                ApiResponse.error(500, "登录失败")
        );
    }
}





    // 注册

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<?>> register(@Valid @RequestBody UserDTO userDTO, HttpServletRequest request) {
        attemptLimiter.register(request.getRemoteAddr());
        try {
            // 第一步：检查两次密码是否一致
            if (!userDTO.getPassword().equals(userDTO.getConfirmPassword())) {
                return ResponseEntity.ok(
                        ApiResponse.error(400, "两次输入的密码不一致")
                );
            }

            // 第二步：检查用户名是否重复
            if (userService.existsByUsername(userDTO.getUsername())) {
                return ResponseEntity.ok(
                        ApiResponse.error(70, "用户名已存在")
                );
            }

            // 第三步：检查邮箱是否重复
            if (userService.existsByEmail(userDTO.getEmail())) {
                return ResponseEntity.ok(
                        ApiResponse.error(70, "邮箱已被注册")
                );
            }

            // 第四步：注册用户
            User user = userService.registerUser(userDTO);

            return ResponseEntity.ok(
                    ApiResponse.success("注册成功", user)
            );

        } catch (Exception e) {
            log.error("注册失败", e);
            return ResponseEntity.ok(
                    ApiResponse.error(500, "注册失败")
            );
        }
    }


    // 忘记密码 - 发送重置邮件
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<?>> forgotPassword(@RequestParam(required = false) String email, HttpServletRequest request) {
        passwordResetService.request(email, request.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success(PasswordResetService.ACCEPTED,
                Map.of("message", PasswordResetService.ACCEPTED)));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<?>> resetPassword(@RequestBody Map<String, String> input) {
        if (input == null) throw new PasswordResetService.ResetException(400, "请填写重置链接和新密码");
        passwordResetService.reset(input.get("token"), input.get("password"), input.get("confirmPassword"));
        return ResponseEntity.ok(ApiResponse.success("密码已修改，请重新登录"));
    }
}

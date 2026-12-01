package com.example.campussecondhand.service;

import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.util.JwtUtil;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class CurrentUserService {
    private final JwtUtil jwtUtil;
    private final UserRepository users;

    public CurrentUserService(JwtUtil jwtUtil, UserRepository users) {
        this.jwtUtil = jwtUtil;
        this.users = users;
    }

    public Optional<User> find(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return Optional.empty();
        }
        Long userId = jwtUtil.getUserIdFromToken(authorization.substring(7).trim());
        if (userId == null || userId <= 0) {
            return Optional.empty();
        }
        return Optional.ofNullable(users.selectById(userId))
                .filter(user -> user.getId() != null
                        && Integer.valueOf(1).equals(user.getStatus())
                        && Integer.valueOf(0).equals(user.getDeleted()))
                .filter(user -> jwtUtil.hasCurrentCredentials(authorization.substring(7).trim(), user));
    }
}

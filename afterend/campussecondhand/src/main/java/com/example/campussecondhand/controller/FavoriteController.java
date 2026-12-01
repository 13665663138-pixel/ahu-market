package com.example.campussecondhand.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.campussecondhand.common.ApiResponse;
import com.example.campussecondhand.entity.Favorite;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.FavoriteRepository;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.service.CurrentUserService;
import com.example.campussecondhand.service.FavoriteService;
import com.example.campussecondhand.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/favorites")
public class FavoriteController {

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CurrentUserService currentUserService;

    @Autowired private FavoriteService favoriteService;
    @Autowired private ProductRepository productRepository;

    private Optional<User> getUserFromToken(String authHeader) {
        return currentUserService.find(authHeader);
    }

    @GetMapping("/my")
    public ResponseEntity<ApiResponse<?>> getMyFavorites(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        QueryWrapper<Favorite> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userOpt.get().getId());
        List<Favorite> favorites = favoriteRepository.selectList(wrapper);
        for (Favorite favorite : favorites) {
            var product=productRepository.selectById(favorite.getProductId());
            if(product!=null) {
                boolean privileged=userOpt.get().getId().equals(product.getUserId())||Integer.valueOf(1).equals(userOpt.get().getRole());
                if(!privileged&&(Integer.valueOf(2).equals(product.getStatus())
                        ||!com.example.campussecondhand.service.OrderService.isActive(userRepository.selectById(product.getUserId()))))product=null;
            }
            favorite.setProduct(product);
        }
        return ResponseEntity.ok(ApiResponse.success("获取成功", favorites));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> getFavoriteById(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        Favorite favorite = favoriteRepository.selectById(id);
        if (favorite == null) {
            return ResponseEntity.ok(ApiResponse.error(404, "收藏不存在"));
        }
        if (!favorite.getUserId().equals(userOpt.get().getId())) {
            return ResponseEntity.ok(ApiResponse.error(403, "无权访问此收藏"));
        }
        return ResponseEntity.ok(ApiResponse.success("获取成功", favorite));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<?>> createFavorite(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Favorite favorite) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        return ResponseEntity.ok(ApiResponse.success("收藏成功", favoriteService.add(userOpt.get(), favorite == null ? null : favorite.getProductId())));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> deleteFavorite(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        Favorite favorite = favoriteRepository.selectById(id);
        if (favorite == null) {
            return ResponseEntity.ok(ApiResponse.error(404, "收藏不存在"));
        }
        if (!favorite.getUserId().equals(userOpt.get().getId())) {
            return ResponseEntity.ok(ApiResponse.error(403, "无权操作此收藏"));
        }
        favoriteRepository.deleteById(id);
        return ResponseEntity.ok(ApiResponse.success("取消收藏成功", null));
    }

    @GetMapping("/product/{productId}")
    public ResponseEntity<ApiResponse<?>> checkFavorite(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long productId) {
        Optional<User> userOpt = getUserFromToken(authHeader);
        if (userOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.error(401, "未登录或登录已过期"));
        }
        QueryWrapper<Favorite> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userOpt.get().getId()).eq("product_id", productId);
        return ResponseEntity.ok(ApiResponse.success("获取成功", favoriteRepository.selectCount(wrapper) > 0));
    }
}

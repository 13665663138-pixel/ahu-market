package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.campussecondhand.entity.*;
import com.example.campussecondhand.repository.*;
import com.example.campussecondhand.exception.OrderOperationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;

@Service
public class FavoriteService {
    private final FavoriteRepository favorites;
    private final ProductRepository products;
    public FavoriteService(FavoriteRepository favorites, ProductRepository products) { this.favorites=favorites; this.products=products; }
    @Transactional
    public Favorite add(User actor, Long productId) {
        if (!OrderService.isActive(actor)) throw new OrderOperationException(401,"请先登录或重新登录");
        if (productId==null || productId<=0) throw new OrderOperationException(400,"商品ID无效");
        Product product=products.findByIdForUpdate(productId);
        if (product==null) throw new OrderOperationException(404,"商品不存在");
        var existing=favorites.selectList(new QueryWrapper<Favorite>().eq("user_id",actor.getId()).eq("product_id",productId).orderByAsc("id"));
        if (!existing.isEmpty()) return existing.get(0);
        Favorite favorite=new Favorite(); favorite.setUserId(actor.getId()); favorite.setProductId(productId); favorite.setCreatedTime(LocalDateTime.now());
        if(favorites.insert(favorite)!=1) throw new OrderOperationException(409,"收藏失败，请重试");
        return favorite;
    }
}

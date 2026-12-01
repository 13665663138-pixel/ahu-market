package com.example.campussecondhand.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.campussecondhand.entity.Order;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface OrderRepository extends BaseMapper<Order> {
    @Select("SELECT id FROM orders WHERE status=0 AND created_time <= #{cutoff} "
            + "AND paid_time IS NULL AND (transaction_id IS NULL OR transaction_id='') "
            + "AND id > #{afterId} ORDER BY id LIMIT #{limit}")
    java.util.List<Long> findExpiredUnpaidIds(@Param("cutoff") java.time.LocalDateTime cutoff,
                                            @Param("afterId") long afterId, @Param("limit") int limit);

    @Select("SELECT * FROM orders WHERE id = #{id} FOR UPDATE")
    Order findByIdForUpdate(@Param("id") Long id);

    @Select("SELECT * FROM orders WHERE product_id = #{productId} AND status IN (0, 1, 2) FOR UPDATE")
    java.util.List<Order> findActiveForProductForUpdate(@Param("productId") Long productId);
}

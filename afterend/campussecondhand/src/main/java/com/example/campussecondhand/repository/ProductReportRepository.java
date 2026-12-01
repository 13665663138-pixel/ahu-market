package com.example.campussecondhand.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.campussecondhand.entity.ProductReport;
import org.apache.ibatis.annotations.*;
import java.util.List;

public interface ProductReportRepository extends BaseMapper<ProductReport> {
    @Select("SELECT * FROM product_reports WHERE id=#{id} FOR UPDATE")
    ProductReport findForUpdate(@Param("id") Long id);

    @Select("<script>SELECT * FROM product_reports WHERE 1=1 "
            + "<if test='reporterId != null'>AND reporter_id=#{reporterId} </if>"
            + "<if test='status != null'>AND status=#{status} </if>"
            + "ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<ProductReport> list(@Param("reporterId") Long reporterId, @Param("status") Integer status,
                             @Param("offset") long offset, @Param("limit") int limit);
}

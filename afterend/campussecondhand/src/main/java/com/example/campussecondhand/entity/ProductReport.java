package com.example.campussecondhand.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("product_reports")
public class ProductReport {
    @TableId(type = IdType.AUTO) public Long id;
    public Long productId;
    public Long reporterId;
    public String productTitle;
    public String productDescription;
    public String reason;
    public String details;
    /** 0 pending, 1 upheld and hidden, 2 dismissed. */
    public Integer status;
    public Long reviewerId;
    public String reviewNote;
    public LocalDateTime createdTime;
    public LocalDateTime reviewedTime;
}

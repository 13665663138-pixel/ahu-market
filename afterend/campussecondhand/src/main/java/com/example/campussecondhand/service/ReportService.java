package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.example.campussecondhand.entity.*;
import com.example.campussecondhand.exception.OrderOperationException;
import com.example.campussecondhand.repository.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

@Service
public class ReportService {
    private static final Set<String> REASONS = Set.of("fraud", "prohibited", "misleading", "other");
    private final ProductReportRepository reports;
    private final ProductRepository products;
    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private volatile boolean storageReady;

    public ReportService(ProductReportRepository reports, ProductRepository products, JdbcTemplate jdbc, UserRepository users) {
        this.reports = reports; this.products = products; this.jdbc = jdbc; this.users=users;
    }

    private boolean hasStorage() {
        if (storageReady) return true;
        Boolean available = jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            try (var tables = connection.getMetaData().getTables(connection.getCatalog(), null, null, new String[]{"TABLE"})) {
                while (tables.next()) if ("product_reports".equalsIgnoreCase(tables.getString("TABLE_NAME"))) return true;
            }
            return false;
        });
        storageReady = Boolean.TRUE.equals(available);
        return storageReady;
    }

    private void requireStorage() {
        if (!hasStorage()) throw failure(503, "举报功能尚未启用，请管理员先完成数据库更新");
    }

    // Called with the product row locked, preventing a review/relist race.
    public void requirePublishable(Long productId) {
        if (hasStorage() && reports.selectCount(new QueryWrapper<ProductReport>()
                .eq("product_id", productId).eq("status", 1)) > 0)
            throw failure(409, "商品已因举报审核被隐藏，不能重新公开");
    }

    @Transactional
    public ProductReport submit(User actor, Long productId, String reason, String details) {
        requireUser(actor);
        if (productId == null || productId <= 0 || !REASONS.contains(reason == null ? "" : reason))
            throw failure(400, "请选择有效的商品和举报原因");
        String text = text(details, 5, 500, "举报说明需要5至500个字符");
        requireStorage();
        Product product = products.findByIdForUpdate(productId);
        if (product == null) throw failure(404, "商品不存在");
        if(Integer.valueOf(2).equals(product.getStatus())||!OrderService.isActive(users.selectById(product.getUserId())))
            throw failure(404,"商品当前不可查看");
        if (actor.getId().equals(product.getUserId())) throw failure(400, "不能举报自己发布的商品");
        if (reports.selectCount(new QueryWrapper<ProductReport>().eq("reporter_id", actor.getId()).eq("product_id", productId)) > 0)
            throw failure(409, "你已经举报过这件商品，可在我的举报中查看处理结果");
        ProductReport report = new ProductReport();
        report.productId = productId; report.reporterId = actor.getId();
        report.productTitle = product.getTitle(); report.productDescription = product.getDescription();
        report.reason = reason; report.details = text; report.status = 0; report.createdTime = LocalDateTime.now();
        try {
            if (reports.insert(report) != 1) throw failure(409, "举报提交失败，请重试");
        } catch (DuplicateKeyException e) { throw failure(409, "你已经举报过这件商品"); }
        return report;
    }

    public Map<String, Object> list(User actor, boolean admin, Integer status, int page, int size) {
        requireUser(actor);
        if (admin) requireAdmin(actor);
        if (page < 1 || page > 10000 || size < 1 || size > 50 || (status != null && (status < 0 || status > 2)))
            throw failure(400, "分页或状态参数无效");
        requireStorage();
        Long reporter = admin ? null : actor.getId();
        var query = new QueryWrapper<ProductReport>();
        if (reporter != null) query.eq("reporter_id", reporter);
        if (status != null) query.eq("status", status);
        return Map.of("items", reports.list(reporter, status, (long) (page - 1) * size, size),
                "total", reports.selectCount(query), "page", page, "pageSize", size);
    }

    @Transactional
    public ProductReport review(User admin, Long id, String action, String note) {
        requireAdmin(admin);
        if (id == null || id <= 0 || !("hide".equals(action) || "dismiss".equals(action)))
            throw failure(400, "请选择有效的处理方式");
        String reviewNote = text(note, 5, 500, "处理说明需要5至500个字符");
        requireStorage();
        ProductReport snapshot = reports.selectById(id);
        if (snapshot == null) throw failure(404, "举报记录不存在");
        // Use the same product-first lock order as checkout, editing and order cancellation.
        Product product = products.findByIdForUpdate(snapshot.productId);
        ProductReport report = reports.findForUpdate(id);
        if (report == null) throw failure(404, "举报记录不存在");
        if (!Integer.valueOf(0).equals(report.status)) throw failure(409, "举报已处理，请刷新列表");
        if ("hide".equals(action) && product != null) {
            // Hide content without cancelling, deleting or rewriting any associated order history.
            if (!Integer.valueOf(2).equals(product.getStatus())) {
                if (products.update(null, new UpdateWrapper<Product>().eq("id", product.getId())
                        .set("status", 2).set("updated_time", LocalDateTime.now())) != 1)
                    throw failure(409, "商品状态保存失败，请重试");
            }
        }
        report.status = "hide".equals(action) ? 1 : 2;
        report.reviewerId = admin.getId(); report.reviewNote = reviewNote; report.reviewedTime = LocalDateTime.now();
        if (reports.updateById(report) != 1) throw failure(409, "处理记录保存失败，请重试");
        return report;
    }

    private static String text(String value, int min, int max, String message) {
        if (value == null || value.trim().length() < min || value.trim().length() > max) throw failure(400, message);
        return value.trim();
    }
    private static void requireUser(User user) { if (!OrderService.isActive(user)) throw failure(401, "请先登录或重新登录"); }
    private static void requireAdmin(User user) {
        requireUser(user);
        if (!Integer.valueOf(1).equals(user.getRole())) throw failure(403, "仅管理员可处理举报");
    }
    private static OrderOperationException failure(int code, String message) { return new OrderOperationException(code, message); }
}

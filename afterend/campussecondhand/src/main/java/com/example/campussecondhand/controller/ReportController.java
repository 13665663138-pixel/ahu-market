package com.example.campussecondhand.controller;

import com.example.campussecondhand.common.ApiResponse;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.exception.OrderOperationException;
import com.example.campussecondhand.service.CurrentUserService;
import com.example.campussecondhand.service.ReportService;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ReportController {
    private final CurrentUserService users;
    private final ReportService reports;
    public ReportController(CurrentUserService users, ReportService reports) { this.users = users; this.reports = reports; }
    private User actor(String authorization) {
        return users.find(authorization).orElseThrow(() -> new OrderOperationException(401, "请先登录或重新登录"));
    }

    @PostMapping("/products/{productId}/reports")
    public ApiResponse<?> submit(@RequestHeader(value="Authorization", required=false) String auth,
                                 @PathVariable Long productId, @RequestBody Map<String, String> body) {
        return ApiResponse.success("举报已提交", reports.submit(actor(auth), productId, body.get("reason"), body.get("details")));
    }
    @GetMapping("/reports/my")
    public ApiResponse<?> mine(@RequestHeader(value="Authorization", required=false) String auth,
                               @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="10") int pageSize) {
        return ApiResponse.success("获取成功", reports.list(actor(auth), false, null, page, pageSize));
    }
    @GetMapping("/admin/reports")
    public ApiResponse<?> list(@RequestHeader(value="Authorization", required=false) String auth,
                               @RequestParam(required=false) Integer status,
                               @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="10") int pageSize) {
        return ApiResponse.success("获取成功", reports.list(actor(auth), true, status, page, pageSize));
    }
    @PutMapping("/admin/reports/{id}")
    public ApiResponse<?> review(@RequestHeader(value="Authorization", required=false) String auth,
                                 @PathVariable Long id, @RequestBody Map<String, String> body) {
        return ApiResponse.success("处理完成", reports.review(actor(auth), id, body.get("action"), body.get("note")));
    }
}

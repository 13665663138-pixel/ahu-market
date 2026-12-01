package com.example.campussecondhand.controller;

import com.example.campussecondhand.common.ApiResponse;
import com.example.campussecondhand.entity.Product;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.service.ProductService;
import com.example.campussecondhand.service.CurrentUserService;
import com.example.campussecondhand.exception.OrderOperationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    @Autowired
    private ProductService productService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CurrentUserService currentUserService;

    private Optional<User> findActiveUser(String authHeader) {
        return currentUserService.find(authHeader);
    }

    @GetMapping("/list")
    public ResponseEntity<ApiResponse<?>> list() {
        List<Product> products = productService.findAllAvailable();
        return ResponseEntity.ok(ApiResponse.success("获取成功", products));
    }

    @GetMapping("/page")
    public ResponseEntity<ApiResponse<?>> page(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="12") int pageSize,
            @RequestParam(required=false) String keyword,@RequestParam(required=false) String category,@RequestParam(required=false) String condition,
            @RequestParam(required=false) BigDecimal minPrice,@RequestParam(required=false) BigDecimal maxPrice,
            @RequestParam(defaultValue="newest") String sort) {
        return ResponseEntity.ok(ApiResponse.success("获取成功",productService.browse(page,pageSize,keyword,category,condition,minPrice,maxPrice,sort)));
    }

    @GetMapping("/my")
    public ResponseEntity<ApiResponse<?>> myProducts(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }
            List<Product> products = productService.findByUserId(userOpt.get().getId());
            return ResponseEntity.ok(ApiResponse.success("获取成功", products));
        } catch (OrderOperationException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(401, "无效的token"));
        }
    }

    @GetMapping("/category/{category}")
    public ResponseEntity<ApiResponse<?>> byCategory(@PathVariable String category) {
        List<Product> products = productService.findByCategory(category);
        return ResponseEntity.ok(ApiResponse.success("获取成功", products));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<?>> search(@RequestParam String keyword) {
        List<Product> products = productService.searchByKeyword(keyword);
        return ResponseEntity.ok(ApiResponse.success("获取成功", products));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> detail(@PathVariable Long id,
            @RequestHeader(value="Authorization",required=false) String auth) {
        Product product = productService.findById(id);
        if(product==null)return ResponseEntity.ok(ApiResponse.error(404,"商品不存在"));
        User seller=userRepository.selectById(product.getUserId());
        boolean restricted=Integer.valueOf(2).equals(product.getStatus())||!com.example.campussecondhand.service.OrderService.isActive(seller);
        boolean privileged=currentUserService.find(auth).filter(actor->actor.getId().equals(product.getUserId())||Integer.valueOf(1).equals(actor.getRole())).isPresent();
        if(restricted&&!privileged)return ResponseEntity.ok(ApiResponse.error(404,"商品当前不可查看"));
        Product viewed=productService.findByIdWithViewCount(id);
        if(viewed==null||Integer.valueOf(2).equals(viewed.getStatus())&&!privileged)
            return ResponseEntity.ok(ApiResponse.error(404,"商品当前不可查看"));
        return ResponseEntity.ok(ApiResponse.success("获取成功",viewed));
    }

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<?>> create(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, Object> params) {
        try {
            // 从 token 中获取当前登录用户
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }
            Long userId = userOpt.get().getId();

            Product product = new Product();
            product.setUserId(userId);
            product.setTitle((String) params.get("title"));
            product.setDescription((String) params.get("description"));
            product.setPrice(new BigDecimal(params.get("price").toString()));
            if (params.get("originalPrice") != null) {
                product.setOriginalPrice(new BigDecimal(params.get("originalPrice").toString()));
            }
            product.setCategory((String) params.get("category"));
            product.setCondition((String) params.get("condition"));
            product.setImages((String) params.get("images"));

            Product created = productService.create(product);
            return ResponseEntity.ok(ApiResponse.success("发布成功", created));
        } catch (OrderOperationException e) {
            throw e;
        } catch (NumberFormatException | ClassCastException | NullPointerException e) {
            return ResponseEntity.ok(ApiResponse.error(400,"请检查商品内容和价格"));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "商品发布失败，请稍后重试"));
        }
    }

    @PutMapping({"/update/{id}", "/{id}"})
    public ResponseEntity<ApiResponse<?>> update(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id,
            @RequestBody Map<String, Object> params) {
        try {
            Optional<User> userOpt = findActiveUser(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "请先登录或重新登录"));
            }
            Product product = productService.findById(id);
            if (product == null) {
                return ResponseEntity.ok(ApiResponse.error(404, "商品不存在"));
            }

            if (!userOpt.get().getId().equals(product.getUserId())) {
                return ResponseEntity.ok(ApiResponse.error(403, "只能修改自己发布的商品"));
            }

            if (params.get("title") != null) product.setTitle((String) params.get("title"));
            if (params.get("description") != null) product.setDescription((String) params.get("description"));
            if (params.get("price") != null) product.setPrice(new BigDecimal(params.get("price").toString()));
            if (params.get("originalPrice") != null) product.setOriginalPrice(new BigDecimal(params.get("originalPrice").toString()));
            if (params.get("category") != null) product.setCategory((String) params.get("category"));
            if (params.get("condition") != null) product.setCondition((String) params.get("condition"));
            if (params.get("images") != null) product.setImages((String) params.get("images"));

            boolean clearOriginalPrice = params.containsKey("originalPrice") && params.get("originalPrice") == null;
            Product updated = clearOriginalPrice ? productService.update(product,true) : productService.update(product);
            return ResponseEntity.ok(ApiResponse.success("更新成功", updated));
        } catch (OrderOperationException e) {
            throw e;
        } catch (NumberFormatException | ClassCastException | NullPointerException e) {
            return ResponseEntity.ok(ApiResponse.error(400,"请检查商品内容和价格"));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "商品更新失败，请稍后重试"));
        }
    }

    @DeleteMapping("/delete/{id}")
    public ResponseEntity<ApiResponse<?>> delete(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }

            Product product = productService.findById(id);
            if (product == null) {
                return ResponseEntity.ok(ApiResponse.error(404, "商品不存在"));
            }
            if (!product.getUserId().equals(userOpt.get().getId())) {
                return ResponseEntity.ok(ApiResponse.error(403, "无权操作"));
            }

            int deleted = productService.delete(id);
            if (deleted > 0) {
                return ResponseEntity.ok(ApiResponse.success("删除成功", null));
            }
            return ResponseEntity.ok(ApiResponse.error(404, "商品不存在"));
        } catch (OrderOperationException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "删除失败"));
        }
    }

    @PutMapping("/sold/{id}")
    public ResponseEntity<ApiResponse<?>> markAsSold(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Optional<User> userOpt = currentUserService.find(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "用户不存在"));
            }

            Product product = productService.findById(id);
            if (product != null && !product.getUserId().equals(userOpt.get().getId())) {
                return ResponseEntity.ok(ApiResponse.error(403, "无权操作"));
            }

            boolean success = productService.markAsSold(id);
            if (success) {
                return ResponseEntity.ok(ApiResponse.success("已标记为已售出", null));
            }
            return ResponseEntity.ok(ApiResponse.error(404, "商品不存在"));
        } catch (OrderOperationException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "操作失败"));
        }
    }

    // Legacy maintenance is disabled: mismatched image names must never delete real listings.
    @PostMapping("/update-images")
    public ResponseEntity<ApiResponse<?>> updateImages(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, Object> params) {
        try {
            Optional<User> userOpt = findActiveUser(authHeader);
            if (userOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error(401, "请先登录或重新登录"));
            }
            if (!Integer.valueOf(1).equals(userOpt.get().getRole())) {
                return ResponseEntity.ok(ApiResponse.error(403, "仅管理员可以执行批量图片维护"));
            }
            return ResponseEntity.ok(ApiResponse.error(410,"旧图片维护接口已停用，请通过商品编辑更新图片；不会自动删除商品"));
        } catch (OrderOperationException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(500, "操作失败，请稍后重试"));
        }
    }
}

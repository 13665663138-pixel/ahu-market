package com.example.campussecondhand.service;

import com.example.campussecondhand.entity.Product;
import com.example.campussecondhand.repository.ProductRepository;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.repository.OrderRepository;
import com.example.campussecondhand.exception.OrderOperationException;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ProductService {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ObjectProvider<ReportService> reportServices;

    public List<Product> findAllAvailable() {
        return productRepository.findAllAvailable();
    }

    public Map<String,Object> browse(int page,int size,String keyword,String category,String condition,
                                     BigDecimal min,BigDecimal max,String sort) {
        if(page<1||page>10000||size<1||size>50)throw new OrderOperationException(400,"分页参数无效");
        if(keyword!=null&&keyword.length()>100||category!=null&&category.length()>64)
            throw new OrderOperationException(400,"搜索条件过长");
        if(condition!=null&&!condition.isBlank()&&!List.of("new","like-new","good","fair").contains(condition))
            throw new OrderOperationException(400,"成色条件无效");
        for(BigDecimal value:new BigDecimal[]{min,max})if(value!=null&&(value.signum()<0||value.scale()>2||value.compareTo(new BigDecimal("9999999999.99"))>0))
            throw new OrderOperationException(400,"价格范围无效");
        if(min!=null&&max!=null&&min.compareTo(max)>0)throw new OrderOperationException(400,"最低价格不能大于最高价格");
        if(!List.of("newest","price-low","price-high","views").contains(sort))throw new OrderOperationException(400,"排序条件无效");
        var filter=new QueryWrapper<Product>().eq("status",0).inSql("user_id","SELECT id FROM users WHERE status=1 AND deleted=0");
        if(keyword!=null&&!keyword.isBlank())filter.and(q->q.like("title",keyword.trim()).or().like("description",keyword.trim()));
        if(category!=null&&!category.isBlank()&&!"all".equals(category))filter.eq("category",category);
        if(condition!=null&&!condition.isBlank()) {
            // Read legacy Chinese values without rewriting existing products.
            var values=switch(condition) {
                case "new" -> List.of("new","全新","全新未使用");
                case "like-new" -> List.of("like-new","几乎全新");
                case "good" -> List.of("good","良好","轻微使用痕迹");
                default -> List.of("fair","一般","明显使用痕迹","有磨损","有磨损/瑕疵");
            };
            filter.in("`condition`",values);
        }
        if(min!=null)filter.ge("price",min);
        if(max!=null)filter.le("price",max);
        long total=productRepository.selectCount(filter);
        switch(sort) {
            case "price-low" -> filter.orderByAsc("price").orderByDesc("id");
            case "price-high" -> filter.orderByDesc("price","id");
            case "views" -> filter.orderByDesc("view_count","id");
            default -> filter.orderByDesc("created_time","id");
        }
        // Only validated integers reach the LIMIT clause; filter values stay bound SQL parameters.
        filter.last("LIMIT "+size+" OFFSET "+((long)(page-1)*size));
        List<Product> items=productRepository.selectList(filter);
        items.forEach(product->product.setImages(com.example.campussecondhand.util.ProductImages.first(product.getImages())));
        return Map.of("items",items,"total",total,"page",page,"pageSize",size);
    }

    public List<Product> findByUserId(Long userId) {
        return productRepository.findByUserId(userId);
    }

    public List<Product> findByCategory(String category) {
        return productRepository.findByCategory(category);
    }

    public List<Product> searchByKeyword(String keyword) {
        return productRepository.searchByKeyword(keyword);
    }

    public Product findById(Long id) {
        return productRepository.selectById(id);
    }

    public Product findByIdWithViewCount(Long id) {
        Product product = productRepository.selectById(id);
        if (product != null) {
            // 浏览计数只更新自身字段，避免覆盖并发下单产生的商品状态。
            productRepository.update(null, new UpdateWrapper<Product>().eq("id", id)
                    .setSql("view_count = COALESCE(view_count, 0) + 1"));
            product = productRepository.selectById(id);
        }
        return product;
    }

    // 根据商品名称自动分类
    private String autoCategorize(String title) {
        // 分类映射
        Map<String, List<String>> categoryMapping = new HashMap<>();
        categoryMapping.put("books", Arrays.asList("书", "教材", "课本", "小说", "简史", "传", "四世同堂", "在细雨中呼喊", "堂吉坷德", "明朝那些事儿", "活着", "狂人日记", "许三观卖血记", "资治通鉴"));
        categoryMapping.put("electronics", Arrays.asList("手机", "电脑", "平板", "耳机", "相机", "电子"));
        categoryMapping.put("transport", Arrays.asList("自行车", "电动车", "出行", "车"));
        categoryMapping.put("gaming", Arrays.asList("游戏", "手柄", "键盘", "鼠标", "游戏机"));
        categoryMapping.put("clothing", Arrays.asList("衣服", "裤子", "鞋子", "帽子", "服饰"));
        categoryMapping.put("living", Arrays.asList("生活用品", "家具", "被子", "枕头", "厨具"));
        
        // 匹配分类
        for (Map.Entry<String, List<String>> entry : categoryMapping.entrySet()) {
            String category = entry.getKey();
            List<String> keywords = entry.getValue();
            for (String keyword : keywords) {
                if (title.contains(keyword)) {
                    return category;
                }
            }
        }
        return "other"; // 默认分类
    }

    public Product create(Product product) {
        validate(product,true);
        product.setCreatedTime(LocalDateTime.now());
        product.setUpdatedTime(LocalDateTime.now());
        product.setViewCount(0);
        product.setStatus(0);
        
        // 自动分类
        if (product.getCategory() == null || product.getCategory().isEmpty()) {
            product.setCategory(autoCategorize(product.getTitle()));
        }
        
        if(productRepository.insert(product)!=1)throw new OrderOperationException(409,"商品发布失败，请重试");
        return product;
    }

    @Transactional
    public Product update(Product product) {
        return update(product,false);
    }

    @Transactional
    public Product update(Product product, boolean clearOriginalPrice) {
        if(clearOriginalPrice && product!=null)product.setOriginalPrice(null);
        validate(product,false);
        Product current = productRepository.findByIdForUpdate(product.getId());
        if (current == null) {
            throw new OrderOperationException(404, "商品不存在");
        }
        requireNoActiveOrder(current.getId());
        product.setUserId(current.getUserId());
        product.setStatus(current.getStatus());
        product.setViewCount(current.getViewCount());
        product.setCreatedTime(current.getCreatedTime());
        product.setSoldTime(current.getSoldTime());
        product.setUpdatedTime(LocalDateTime.now());
        if(clearOriginalPrice)productRepository.update(product,new UpdateWrapper<Product>().eq("id",product.getId()).set("original_price",null));
        else productRepository.updateById(product);
        return product;
    }

    @Transactional
    public int delete(Long id) {
        if (productRepository.findByIdForUpdate(id) == null) { return 0; }
        requireNoActiveOrder(id);
        return productRepository.deleteById(id);
    }

    @Transactional
    public boolean markAsSold(Long id) {
        Product product = productRepository.findByIdForUpdate(id);
        if (product != null) {
            requireNoActiveOrder(id);
            requirePublishable(id);
            product.setStatus(1);
            product.setSoldTime(LocalDateTime.now());
            product.setUpdatedTime(LocalDateTime.now());
            productRepository.updateById(product);
            return true;
        }
        return false;
    }

    @Transactional
    public Product changeStatus(Long id, Integer status) {
        if (status == null || status < 0 || status > 2) {
            throw new OrderOperationException(400, "商品状态无效");
        }
        Product product = productRepository.findByIdForUpdate(id);
        if (product == null) { throw new OrderOperationException(404, "商品不存在"); }
        requireNoActiveOrder(id);
        if (status != 2) requirePublishable(id);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime soldTime = status == 1 ? now : null;
        productRepository.update(null, new UpdateWrapper<Product>().eq("id", id)
                .set("status", status).set("sold_time", soldTime).set("updated_time", now));
        product.setStatus(status);
        product.setSoldTime(soldTime);
        product.setUpdatedTime(now);
        return product;
    }

    @Transactional
    public int changeStatuses(List<Long> ids, Integer status) {
        // 批量操作固定锁顺序，任一商品被订单占用时整批回滚。
        List<Long> sortedIds = ids.stream().distinct().sorted().toList();
        for (Long id : sortedIds) { changeStatus(id, status); }
        return sortedIds.size();
    }

    private void validate(Product product,boolean creating) {
        if(product==null)throw new OrderOperationException(400,"商品内容不能为空");
        if(creating||product.getTitle()!=null) {
            if(product.getTitle()==null||product.getTitle().isBlank()||product.getTitle().trim().length()>255)
                throw new OrderOperationException(400,"商品名称需要1至255个字符");
            product.setTitle(product.getTitle().trim());
        }
        if(creating&&product.getPrice()==null)throw new OrderOperationException(400,"请填写商品价格");
        if(product.getPrice()!=null) {
            BigDecimal price=product.getPrice();
            if(price.signum()<=0||price.scale()>2||price.compareTo(new BigDecimal("21474836.47"))>0)
                throw new OrderOperationException(400,"商品价格需要大于0、最多两位小数，且不能超过21474836.47元");
        }
        if(product.getOriginalPrice()!=null&&(product.getOriginalPrice().signum()<0||product.getOriginalPrice().scale()>2||product.getOriginalPrice().compareTo(new BigDecimal("9999999999.99"))>0))
            throw new OrderOperationException(400,"原价无效");
        if(product.getDescription()!=null&&product.getDescription().length()>10000)throw new OrderOperationException(400,"商品描述过长");
        if(product.getCategory()!=null&&product.getCategory().length()>64)throw new OrderOperationException(400,"商品分类过长");
        if(product.getCondition()!=null&&product.getCondition().length()>32)throw new OrderOperationException(400,"商品成色字段过长");
        if(product.getImages()!=null&&product.getImages().length()>8*1024*1024)throw new OrderOperationException(400,"商品图片总量过大，请减少图片");
    }

    private void requirePublishable(Long id) {
        var reports = reportServices == null ? null : reportServices.getIfAvailable();
        if (reports != null) reports.requirePublishable(id);
    }

    private void requireNoActiveOrder(Long id) {
        if (!orderRepository.findActiveForProductForUpdate(id).isEmpty()) {
            throw new OrderOperationException(409, "商品存在进行中的订单，请先处理订单");
        }
    }
}

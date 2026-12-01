package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.campussecondhand.controller.OrderController;
import com.example.campussecondhand.entity.Order;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.exception.GlobalExceptionHandler;
import com.example.campussecondhand.exception.OrderOperationException;
import com.example.campussecondhand.repository.OrderRepository;
import com.example.campussecondhand.repository.ProductRepository;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.util.JwtUtil;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringJUnitConfig(OrderSafetyTest.Config.class)
class OrderSafetyTest {
    @Autowired private OrderService service;
    @Autowired private ProductService productService;
    @Autowired private UserRepository users;
    @Autowired private OrderRepository orders;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private OrderController controller;
    @Autowired private JwtUtil jwt;
    private MockMvc mvc;

    @Configuration
    @EnableTransactionManagement
    @MapperScan(basePackageClasses = OrderRepository.class)
    @Import({OrderService.class, ProductService.class, CurrentUserService.class, OrderController.class, OrderExpirationPolicy.class})
    static class Config {
        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource(
                    "jdbc:h2:mem:order_safety;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000", "sa", "");
        }

        @Bean
        DataSourceTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true);
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setConfiguration(configuration);
            return factory.getObject();
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) { return new JdbcTemplate(dataSource); }

        @Bean
        JwtUtil jwtUtil() { return mock(JwtUtil.class); }
    }

    @BeforeEach
    void resetDatabase() {
        assertTrue(jdbc.getDataSource() instanceof DriverManagerDataSource);
        assertTrue(((DriverManagerDataSource) jdbc.getDataSource()).getUrl().startsWith("jdbc:h2:mem:order_safety"));
        jdbc.execute("DROP ALL OBJECTS");
        jdbc.execute("""
                CREATE TABLE users (id BIGINT PRIMARY KEY, username VARCHAR(100), email VARCHAR(254),
                password VARCHAR(255), phone VARCHAR(32), avatar CLOB, status INT DEFAULT 1,
                role INT DEFAULT 0, created_time TIMESTAMP, updated_time TIMESTAMP, deleted INT DEFAULT 0)
                """);
        jdbc.execute("""
                CREATE TABLE products (id BIGINT PRIMARY KEY, user_id BIGINT, title VARCHAR(255),
                description CLOB, price DECIMAL(12,2), original_price DECIMAL(12,2), category VARCHAR(100),
                `condition` VARCHAR(50), images CLOB, view_count INT DEFAULT 0, status INT DEFAULT 0,
                created_time TIMESTAMP, updated_time TIMESTAMP, sold_time TIMESTAMP)
                """);
        jdbc.execute("""
                CREATE TABLE orders (id BIGINT AUTO_INCREMENT PRIMARY KEY, order_no VARCHAR(64) UNIQUE,
                buyer_id BIGINT, seller_id BIGINT, product_id BIGINT, price DECIMAL(12,2), status INT,
                payment_method VARCHAR(50), transaction_id VARCHAR(128), created_time TIMESTAMP,
                updated_time TIMESTAMP, paid_time TIMESTAMP, completed_time TIMESTAMP)
                """);
        jdbc.update("INSERT INTO users(id,username) VALUES (1,'buyer'),(2,'seller'),(3,'other')");
        jdbc.update("INSERT INTO products(id,user_id,title,price,status) VALUES(10,2,'Cup',10.00,0)");
        reset(jwt);
        when(jwt.hasCurrentCredentials(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(User.class))).thenReturn(true);
        when(jwt.getUserIdFromToken("buyer-token")).thenReturn(1L);
        when(jwt.getUserIdFromToken("seller-token")).thenReturn(2L);
        when(jwt.getUserIdFromToken("other-token")).thenReturn(3L);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private User user(long id) { return users.selectById(id); }
    private Order create() { return service.create(user(1), 10L); }
    private int productStatus() { return jdbc.queryForObject("SELECT status FROM products WHERE id=10", Integer.class); }
    private int orderCount() { return jdbc.queryForObject("SELECT COUNT(*) FROM orders", Integer.class); }
    private LocalDateTime cutoff() { return LocalDateTime.of(2026, 11, 26, 12, 0); }
    private Order expiredOrder() {
        Order order = create();
        jdbc.update("UPDATE orders SET created_time=? WHERE id=?", cutoff().minusMinutes(1), order.getId());
        return order;
    }
    private void expectCode(int code, Runnable operation) {
        assertEquals(code, assertThrows(OrderOperationException.class, operation::run).getCode());
    }

    @Test
    void editingCanClearOptionalOriginalPriceWithoutChangingStoredSalePrice() {
        jdbc.update("UPDATE products SET original_price=20 WHERE id=10");
        var edit=new com.example.campussecondhand.entity.Product();edit.setId(10L);edit.setTitle("Edited Cup");
        productService.update(edit,true);
        assertNull(jdbc.queryForObject("SELECT original_price FROM products WHERE id=10",BigDecimal.class));
        assertEquals(new BigDecimal("10.00"),jdbc.queryForObject("SELECT price FROM products WHERE id=10",BigDecimal.class));
    }

    @Test
    void completingAnOrderCannotRestoreModeratedContent() {
        Order order=create();
        jdbc.update("UPDATE orders SET status=2 WHERE id=?",order.getId());
        jdbc.update("UPDATE products SET status=2 WHERE id=10");
        service.changeStatus(user(1),order.getId(),3);
        assertEquals(3,orders.selectById(order.getId()).getStatus());
        assertEquals(2,productStatus());
    }

    @Test
    void productBrowsingUsesServerFiltersStablePagesAndPreservesStoredGallery() {
        jdbc.update("UPDATE products SET description='needle',category='living',images=? WHERE id=10","[\"/sample/a.png\",\"/sample/b.png\"]");
        jdbc.execute("INSERT INTO products(id,user_id,title,description,price,status,category,`condition`) VALUES(11,2,'Book','needle',5,0,'books','good'),(12,2,'Hidden needle','needle',1,2,'books','good'),(13,2,'Reserved needle','needle',2,3,'books','good')");
        var first=productService.browse(1,1,"needle",null,null,null,null,"price-low");
        assertEquals(2L,first.get("total"));
        assertEquals(11L,((com.example.campussecondhand.entity.Product)((List<?>)first.get("items")).get(0)).getId());
        var second=productService.browse(2,1,"needle",null,null,null,null,"price-low");
        var cup=(com.example.campussecondhand.entity.Product)((List<?>)second.get("items")).get(0);
        assertEquals(10L,cup.getId());assertEquals("/sample/a.png",cup.getImages());
        assertEquals("[\"/sample/a.png\",\"/sample/b.png\"]",jdbc.queryForObject("SELECT images FROM products WHERE id=10",String.class));
        var filtered=productService.browse(1,12,null,"books","good",new BigDecimal("5.00"),new BigDecimal("5.00"),"newest");
        assertEquals(1L,filtered.get("total"));
        jdbc.update("UPDATE users SET status=0 WHERE id=2");
        assertEquals(0L,productService.browse(1,12,null,null,null,null,null,"newest").get("total"));
    }

    @Test
    void conditionFilterIncludesLegacyChineseValuesWithoutChangingStoredData() {
        jdbc.update("UPDATE products SET `condition`='轻微使用痕迹' WHERE id=10");
        assertEquals(1L,productService.browse(1,12,null,null,"good",null,null,"newest").get("total"));
        assertEquals(0L,productService.browse(1,12,null,null,"new",null,null,"newest").get("total"));
        assertEquals("轻微使用痕迹",jdbc.queryForObject("SELECT `condition` FROM products WHERE id=10",String.class));
    }

    @Test
    void invalidBrowseParametersCannotInjectSqlOrProduceUnboundedLists() {
        expectCode(400,()->productService.browse(0,12,null,null,null,null,null,"newest"));
        expectCode(400,()->productService.browse(1,100000,null,null,null,null,null,"newest"));
        expectCode(400,()->productService.browse(1,12,null,null,null,null,null,"price;DROP TABLE products"));
        expectCode(400,()->productService.browse(1,12,null,null,null,BigDecimal.TEN,BigDecimal.ONE,"newest"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM products",Integer.class));
    }

    @Test
    void publishingInvalidProductsDoesNotInsertOrChangeStoredProducts() {
        var product=new com.example.campussecondhand.entity.Product();product.setUserId(2L);product.setPrice(BigDecimal.TEN);product.setTitle(" ");
        expectCode(400,()->productService.create(product));
        product.setTitle("Invalid price");product.setPrice(new BigDecimal("0.001"));
        expectCode(400,()->productService.create(product));
        product.setId(10L);product.setTitle("");product.setPrice(null);
        expectCode(400,()->productService.update(product));
        assertEquals("Cup",jdbc.queryForObject("SELECT title FROM products WHERE id=10",String.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM products",Integer.class));
    }

    @Test
    void expirationReleasesReservationKeepsHistoryAndCanBeRetried() {
        Order order = expiredOrder();
        assertTrue(service.expireUnpaidOrder(order.getId(), cutoff()));
        assertFalse(service.expireUnpaidOrder(order.getId(), cutoff()));
        assertEquals(4, orders.selectById(order.getId()).getStatus());
        assertEquals(0, productStatus());
        assertEquals(1, orderCount());
        assertNull(orders.selectById(order.getId()).getPaidTime());
        assertNull(jdbc.queryForObject("SELECT sold_time FROM products WHERE id=10", java.sql.Timestamp.class));
        service.create(user(3), 10L);
        assertEquals(2, orderCount());
    }

    @Test
    void expirationHonorsExactDeadlineAndSkipsRecentOrUndatedOrders() {
        Order order = create();
        jdbc.update("UPDATE orders SET created_time=? WHERE id=?", cutoff().plusNanos(1_000_000), order.getId());
        assertFalse(service.expireUnpaidOrder(order.getId(), cutoff()));
        jdbc.update("UPDATE orders SET created_time=NULL WHERE id=?", order.getId());
        assertFalse(service.expireUnpaidOrder(order.getId(), cutoff()));
        jdbc.update("UPDATE orders SET created_time=? WHERE id=?", cutoff(), order.getId());
        assertTrue(service.expireUnpaidOrder(order.getId(), cutoff()));
    }

    @Test
    void candidateQueryFiltersPaymentEvidenceStatusAndPaginatesWithoutOffset() {
        Order order = expiredOrder();
        assertEquals(List.of(order.getId()), orders.findExpiredUnpaidIds(cutoff(), 0, 100));
        jdbc.update("UPDATE orders SET paid_time=CURRENT_TIMESTAMP WHERE id=?", order.getId());
        assertTrue(orders.findExpiredUnpaidIds(cutoff(), 0, 100).isEmpty());
        jdbc.update("UPDATE orders SET paid_time=NULL,transaction_id='test-only-receipt' WHERE id=?", order.getId());
        assertTrue(orders.findExpiredUnpaidIds(cutoff(), 0, 100).isEmpty());
        jdbc.update("UPDATE orders SET transaction_id=NULL,status=1 WHERE id=?", order.getId());
        assertTrue(orders.findExpiredUnpaidIds(cutoff(), 0, 100).isEmpty());
        jdbc.update("UPDATE orders SET status=0 WHERE id=?", order.getId());
        assertTrue(orders.findExpiredUnpaidIds(cutoff(), order.getId(), 100).isEmpty());
        jdbc.update("UPDATE orders SET created_time=? WHERE id=?", cutoff().plusMinutes(1), order.getId());
        assertTrue(orders.findExpiredUnpaidIds(cutoff(), 0, 100).isEmpty());
    }

    @Test
    void staleCandidateCannotCancelAnOrderThatHasJustBeenPaid() {
        Order order = expiredOrder();
        var candidates = orders.findExpiredUnpaidIds(cutoff(), 0, 100);
        jdbc.update("UPDATE orders SET status=1,paid_time=CURRENT_TIMESTAMP,transaction_id='test-only-receipt' WHERE id=?", order.getId());
        assertFalse(service.expireUnpaidOrder(candidates.get(0), cutoff()));
        assertEquals(1, orders.selectById(order.getId()).getStatus());
        assertEquals(3, productStatus());
    }

    @Test
    void paymentEvidenceBlocksAutomaticAndManualCancellationEvenWithPendingStatus() {
        Order order = expiredOrder();
        jdbc.update("UPDATE orders SET paid_time=CURRENT_TIMESTAMP WHERE id=?", order.getId());
        assertFalse(service.expireUnpaidOrder(order.getId(), cutoff()));
        expectCode(409, () -> service.changeStatus(user(1), order.getId(), 4));
        jdbc.update("UPDATE orders SET paid_time=NULL,transaction_id='test-only-receipt' WHERE id=?", order.getId());
        assertFalse(service.expireUnpaidOrder(order.getId(), cutoff()));
        expectCode(409, () -> service.changeStatus(user(1), order.getId(), 4));
        assertEquals(0, orders.selectById(order.getId()).getStatus());
        assertEquals(3, productStatus());
    }

    @Test
    void failedAutomaticReleaseRollsBackCancellationForNextRetry() {
        Order order = expiredOrder();
        jdbc.execute("ALTER TABLE products ADD CONSTRAINT reject_expiry_release CHECK(status<>0)");
        assertThrows(RuntimeException.class, () -> service.expireUnpaidOrder(order.getId(), cutoff()));
        assertEquals(0, orders.selectById(order.getId()).getStatus());
        assertEquals(3, productStatus());
        jdbc.execute("ALTER TABLE products DROP CONSTRAINT reject_expiry_release");
        assertTrue(service.expireUnpaidOrder(order.getId(), cutoff()));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {1, 2})
    void automaticExpiryPreservesLegacySoldAndHiddenProducts(int status) {
        Order order = expiredOrder();
        jdbc.update("UPDATE products SET status=? WHERE id=10", status);
        assertTrue(service.expireUnpaidOrder(order.getId(), cutoff()));
        assertEquals(status, productStatus());
    }

    @Test
    void automaticExpiryDoesNotReleaseAnotherActiveOrdersProduct() {
        Order order = expiredOrder();
        jdbc.update("INSERT INTO orders(order_no,product_id,buyer_id,seller_id,status) VALUES('legacy-other',10,3,2,1)");
        assertTrue(service.expireUnpaidOrder(order.getId(), cutoff()));
        assertEquals(3, productStatus());
        assertEquals(1, jdbc.queryForObject("SELECT status FROM orders WHERE order_no='legacy-other'", Integer.class));
    }

    @Test
    void deletedProductsAndMissingOrdersDoNotBreakExpiration() {
        Order order = expiredOrder();
        jdbc.update("DELETE FROM products WHERE id=10");
        assertTrue(service.expireUnpaidOrder(order.getId(), cutoff()));
        assertEquals(1, orderCount());
        assertFalse(service.expireUnpaidOrder(999999L, cutoff()));
    }

    @Test
    void simultaneousExpiryAndManualCancellationLeaveOneConsistentCancellation() throws Exception {
        Order order = expiredOrder();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var automatic = pool.submit(() -> { start.await(); return service.expireUnpaidOrder(order.getId(), cutoff()); });
            var manual = pool.submit(() -> { start.await(); return service.changeStatus(user(1), order.getId(), 4); });
            start.countDown();
            automatic.get(10, TimeUnit.SECONDS);
            assertEquals(4, manual.get(10, TimeUnit.SECONDS).getStatus());
            assertEquals(0, productStatus());
            assertEquals(1, orderCount());
        } finally { pool.shutdownNow(); }
    }

    @Test
    void pendingOrderListIncludesServerDeadlineButCancelledOrderDoesNot() throws Exception {
        Order order = create();
        jdbc.update("UPDATE orders SET created_time=? WHERE id=?", cutoff(), order.getId());
        String deadline = cutoff().plusMinutes(30).atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime().toString();
        mvc.perform(get("/api/orders/my").header("Authorization", "Bearer buyer-token"))
                .andExpect(jsonPath("$.data[0].expiresAt").value(deadline));
        service.changeStatus(user(1), order.getId(), 4);
        mvc.perform(get("/api/orders/my").header("Authorization", "Bearer buyer-token"))
                .andExpect(jsonPath("$.data[0].expiresAt").value(""));
    }

    @Test
    void createUsesStoredPriceAndReservesProductWithoutRecordingASale() {
        Order order = create();
        assertEquals(new BigDecimal("10.00"), order.getPrice());
        assertEquals(1L, order.getBuyerId());
        assertEquals(2L, order.getSellerId());
        assertEquals(0, order.getStatus());
        assertEquals(32, order.getOrderNo().length());
        assertEquals(3, productStatus());
        assertNull(jdbc.queryForObject("SELECT sold_time FROM products WHERE id=10", java.sql.Timestamp.class));
    }

    @Test
    void selfPurchaseCannotCreateOrReserveAnything() {
        expectCode(400, () -> service.create(user(2), 10L));
        assertEquals(0, orderCount());
        assertEquals(0, productStatus());
    }

    @Test
    void disabledBuyerCannotCreateOrder() {
        jdbc.update("UPDATE users SET status=0 WHERE id=1");
        expectCode(401, this::create);
        assertEquals(0, orderCount());
    }

    @Test
    void deletedSellerCannotReceiveNewOrders() {
        jdbc.update("UPDATE users SET deleted=1 WHERE id=2");
        expectCode(409, this::create);
        assertEquals(0, orderCount());
        assertEquals(0, productStatus());
    }

    @Test
    void unavailableProductCannotCreateOrder() {
        jdbc.update("UPDATE products SET status=2 WHERE id=10");
        expectCode(409, this::create);
        assertEquals(0, orderCount());
    }

    @Test
    void duplicateOrdersAreRejectedEvenIfAnOldProductWasRelisted() {
        create();
        jdbc.update("UPDATE products SET status=0 WHERE id=10");
        expectCode(409, () -> service.create(user(3), 10L));
        assertEquals(1, orderCount());
    }

    @Test
    void simultaneousBuyersCanOnlyCreateOneOrder() throws Exception {
        User buyer = user(1);
        User other = user(3);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<String>> attempts = List.of(buyer, other).stream()
                    .map(actor -> pool.submit(() -> {
                        start.await();
                        try {
                            service.create(actor, 10L);
                            return "created";
                        } catch (OrderOperationException e) {
                            assertEquals(409, e.getCode());
                            return "blocked";
                        }
                    })).toList();
            start.countDown();
            String first = attempts.get(0).get(10, TimeUnit.SECONDS);
            String second = attempts.get(1).get(10, TimeUnit.SECONDS);
            assertNotEquals(first, second);
            assertEquals(1, orderCount());
            assertEquals(3, productStatus());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedReservationRollsBackInsertedOrder() {
        jdbc.execute("ALTER TABLE products ADD CONSTRAINT reject_reservation CHECK(status<>3)");
        assertThrows(RuntimeException.class, this::create);
        assertEquals(0, orderCount());
        assertEquals(0, productStatus());
    }

    @Test
    void cancellationReleasesProductAndCanBeRetried() {
        Order order = create();
        service.changeStatus(user(1), order.getId(), 4);
        service.changeStatus(user(1), order.getId(), 4);
        assertEquals(4, orders.selectById(order.getId()).getStatus());
        assertEquals(0, productStatus());
        service.create(user(3), 10L);
        assertEquals(2, orderCount());
        assertEquals(3, productStatus());
    }

    @Test
    void failedReleaseRollsBackOrderCancellation() {
        Order order = create();
        jdbc.execute("ALTER TABLE products ADD CONSTRAINT reject_release CHECK(status<>0)");
        assertThrows(RuntimeException.class, () -> service.changeStatus(user(1), order.getId(), 4));
        assertEquals(0, orders.selectById(order.getId()).getStatus());
        assertEquals(3, productStatus());
    }

    @Test
    void userCannotDeclarePaymentSucceeded() {
        Order order = create();
        expectCode(400, () -> service.changeStatus(user(1), order.getId(), 1));
        assertEquals(0, orders.selectById(order.getId()).getStatus());
    }

    @Test
    void evenAdminCannotDeclarePaymentSucceeded() {
        jdbc.update("UPDATE users SET role=1 WHERE id=3");
        Order order = create();
        expectCode(400, () -> service.changeStatus(user(3), order.getId(), 1));
    }

    @Test
    void unpaidOrderCannotBeDeliveredOrCompleted() {
        Order order = create();
        expectCode(409, () -> service.changeStatus(user(2), order.getId(), 2));
        expectCode(409, () -> service.changeStatus(user(1), order.getId(), 3));
    }

    @Test
    void paidOrderCannotBeCancelledWithoutRefundFlow() {
        Order order = create();
        jdbc.update("UPDATE orders SET status=1 WHERE id=?", order.getId());
        expectCode(409, () -> service.changeStatus(user(1), order.getId(), 4));
        assertEquals(3, productStatus());
    }

    @Test
    void onlySellerDeliversAndOnlyBuyerCompletes() {
        Order order = create();
        jdbc.update("UPDATE orders SET status=1 WHERE id=?", order.getId());
        expectCode(403, () -> service.changeStatus(user(1), order.getId(), 2));
        service.changeStatus(user(2), order.getId(), 2);
        expectCode(403, () -> service.changeStatus(user(2), order.getId(), 3));
        service.changeStatus(user(1), order.getId(), 3);
        assertEquals(3, orders.selectById(order.getId()).getStatus());
        assertNotNull(orders.selectById(order.getId()).getCompletedTime());
        assertEquals(1, productStatus());
    }

    @Test
    void unrelatedUserCannotCancelSomeoneElsesOrder() {
        Order order = create();
        expectCode(403, () -> service.changeStatus(user(3), order.getId(), 4));
        assertEquals(0, orders.selectById(order.getId()).getStatus());
    }

    @Test
    void anonymousOrderRequestReturnsLoginError() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":10}"))
                .andExpect(jsonPath("$.code").value(401));
        assertEquals(0, orderCount());
    }

    @Test
    void changingStatusCannotOverwriteAmountParticipantsOrProduct() throws Exception {
        Order order = create();
        mvc.perform(put("/api/orders/" + order.getId()).header("Authorization", "Bearer buyer-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":4,\"price\":0.01,\"buyerId\":99,\"sellerId\":98,\"productId\":88,\"transactionId\":\"fake\"}"))
                .andExpect(jsonPath("$.code").value(200));
        Order saved = orders.selectById(order.getId());
        assertEquals(new BigDecimal("10.00"), saved.getPrice());
        assertEquals(1L, saved.getBuyerId());
        assertEquals(2L, saved.getSellerId());
        assertEquals(10L, saved.getProductId());
        assertNull(saved.getTransactionId());
    }

    @Test
    void listProvidesNumericIdAndSeparateOrderNumber() throws Exception {
        Order order = create();
        mvc.perform(get("/api/orders/my").header("Authorization", "Bearer buyer-token"))
                .andExpect(jsonPath("$.data[0].id").value(order.getId().intValue()))
                .andExpect(jsonPath("$.data[0].orderNo").value(order.getOrderNo()))
                .andExpect(jsonPath("$.data[0].isBuyer").value(true));
    }

    @Test
    void deletionCannotRemoveSharedOrderHistory() throws Exception {
        Order order = create();
        mvc.perform(delete("/api/orders/" + order.getId()).header("Authorization", "Bearer buyer-token"))
                .andExpect(jsonPath("$.code").value(400));
        assertEquals(1, orderCount());
    }

    @Test
    void reservedProductCannotBeEditedDeletedOrManuallySold() {
        create();
        com.example.campussecondhand.entity.Product edited = new com.example.campussecondhand.entity.Product();
        edited.setId(10L);
        edited.setTitle("Changed");
        expectCode(409, () -> productService.update(edited));
        expectCode(409, () -> productService.delete(10L));
        expectCode(409, () -> productService.markAsSold(10L));
        expectCode(409, () -> productService.changeStatus(10L, 0));
        assertEquals(3, productStatus());
        assertEquals("Cup", jdbc.queryForObject("SELECT title FROM products WHERE id=10", String.class));
    }

    @Test
    void bulkProductStatusFailureRollsBackEarlierChanges() {
        create();
        jdbc.update("INSERT INTO products(id,user_id,title,price,status) VALUES(9,2,'Book',5.00,0)");
        expectCode(409, () -> productService.changeStatuses(List.of(9L, 10L), 2));
        assertEquals(0, jdbc.queryForObject("SELECT status FROM products WHERE id=9", Integer.class));
        assertEquals(3, productStatus());
    }

    @Test
    void sellerCanEditAndDeleteAfterOrderCancellation() {
        Order order = create();
        service.changeStatus(user(1), order.getId(), 4);
        com.example.campussecondhand.entity.Product product = new com.example.campussecondhand.entity.Product();
        product.setId(10L);
        product.setTitle("Updated");
        productService.update(product);
        assertEquals("Updated", jdbc.queryForObject("SELECT title FROM products WHERE id=10", String.class));
        assertEquals(1, productService.delete(10L));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM products", Integer.class));
    }

    @Test
    void productEditCannotRestoreAStaleStatusOrTransferOwnership() {
        com.example.campussecondhand.entity.Product stale = new com.example.campussecondhand.entity.Product();
        stale.setId(10L);
        stale.setUserId(99L);
        stale.setTitle("Updated");
        jdbc.update("UPDATE products SET status=2,view_count=12 WHERE id=10");
        productService.update(stale);
        assertEquals(2, productStatus());
        assertEquals(2L, jdbc.queryForObject("SELECT user_id FROM products WHERE id=10", Long.class));
        assertEquals(12, jdbc.queryForObject("SELECT view_count FROM products WHERE id=10", Integer.class));
    }

    @Test
    void failedCompletionRollsBackOrderAndPreservesReservation() {
        Order order = create();
        jdbc.update("UPDATE orders SET status=2 WHERE id=?", order.getId());
        jdbc.execute("ALTER TABLE products ADD CONSTRAINT reject_sale CHECK(status<>1)");
        assertThrows(RuntimeException.class, () -> service.changeStatus(user(1), order.getId(), 3));
        assertEquals(2, orders.selectById(order.getId()).getStatus());
        assertEquals(3, productStatus());
    }

    @Test
    void legacyPendingOrderCanReleaseOldSoldFlag() {
        Order order = create();
        jdbc.update("UPDATE products SET status=1,sold_time=CURRENT_TIMESTAMP WHERE id=10");
        service.changeStatus(user(1), order.getId(), 4);
        assertEquals(0, productStatus());
        assertNull(jdbc.queryForObject("SELECT sold_time FROM products WHERE id=10", java.sql.Timestamp.class));
    }

    @Test
    void viewingReservedProductPreservesItsStatusAndIncrementsCounter() {
        create();
        jdbc.update("UPDATE products SET view_count=NULL WHERE id=10");
        assertEquals(1, productService.findByIdWithViewCount(10L).getViewCount());
        assertEquals(2, productService.findByIdWithViewCount(10L).getViewCount());
        assertEquals(3, productStatus());
    }
}

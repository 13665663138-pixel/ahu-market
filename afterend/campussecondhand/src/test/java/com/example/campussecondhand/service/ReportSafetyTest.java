package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.campussecondhand.controller.ReportController;
import com.example.campussecondhand.entity.*;
import com.example.campussecondhand.repository.*;
import com.example.campussecondhand.exception.*;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import javax.sql.DataSource;
import java.util.Optional;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringJUnitConfig(ReportSafetyTest.Config.class)
class ReportSafetyTest {
    @Configuration @EnableTransactionManagement @MapperScan(basePackageClasses=ProductRepository.class)
    @Import({ReportService.class, OrderService.class, ProductService.class, ReportController.class})
    static class Config {
        @Bean DataSource dataSource() { return new DriverManagerDataSource("jdbc:h2:mem:report_safety;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000", "sa", ""); }
        @Bean DataSourceTransactionManager transactionManager(DataSource source) { return new DataSourceTransactionManager(source); }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource source) throws Exception {
            var config = new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
            var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(source); factory.setConfiguration(config); return factory.getObject();
        }
        @Bean JdbcTemplate jdbcTemplate(DataSource source) { return new JdbcTemplate(source); }
        @Bean CurrentUserService currentUserService() { return mock(CurrentUserService.class); }
    }
    @Autowired ReportService service;
    @Autowired OrderService orderService;
    @Autowired ProductService productService;
    @Autowired ProductReportRepository reports;
    @Autowired ProductRepository products;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired ReportController controller;
    @Autowired CurrentUserService currentUser;
    private MockMvc mvc;
    @BeforeEach void setup() throws Exception {
        try (var c=jdbc.getDataSource().getConnection()) { assertTrue(c.getMetaData().getURL().startsWith("jdbc:h2:mem:report_safety")); }
        jdbc.execute("DROP ALL OBJECTS");
        new ResourceDatabasePopulator(new FileSystemResource("../../deployment/schema.sql")).execute(jdbc.getDataSource());
        jdbc.execute("INSERT INTO users(id,username,email,password,role) VALUES(1,'buyer','b@example.invalid','test-only',0),(2,'seller','s@example.invalid','test-only',0),(3,'reporter','r@example.invalid','test-only',0),(4,'admin','a@example.invalid','test-only',1)");
        jdbc.execute("INSERT INTO products(id,user_id,title,description,price) VALUES(10,2,'Test book','Original description',10.00),(11,2,'Another book','Description',12.00)");
        reset(currentUser);
        when(currentUser.find("Bearer reporter")).thenAnswer(inv -> Optional.of(users.selectById(3L)));
        mvc=MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }
    private User user(long id) { return users.selectById(id); }
    private ProductReport submit() { return service.submit(user(3),10L,"misleading","Description is inaccurate"); }
    private void code(int code, Runnable task) { assertEquals(code, assertThrows(OrderOperationException.class, task::run).getCode()); }
    @Test void submissionStoresOriginalEvidenceAndDoesNotHideProduct() {
        var r=submit(); jdbc.update("UPDATE products SET title='Edited' WHERE id=10");
        assertEquals("Test book",reports.selectById(r.id).productTitle);
        assertEquals("Original description",reports.selectById(r.id).productDescription);
        assertEquals(0, products.selectById(10L).getStatus());
    }
    @Test void invalidSelfAndDuplicateReportsAreRejected() {
        code(400,()->service.submit(user(2),10L,"other","Self report"));
        code(400,()->service.submit(user(3),10L,"invalid","Details"));
        code(400,()->service.submit(user(3),10L,"other","a"));
        submit(); code(409,this::submit);
        assertEquals(1L,reports.selectCount(null));
    }
    @Test void ordinaryUserCannotListAllReportsOrReview() throws Exception {
        var r=submit(); code(403,()->service.review(user(3),r.id,"hide","Invalid role"));
        mvc.perform(get("/api/admin/reports").header("Authorization","Bearer reporter")).andExpect(jsonPath("$.code").value(403));
        mvc.perform(get("/api/reports/my")).andExpect(jsonPath("$.code").value(401));
    }
    @Test void myReportsCannotReadOtherUsersDataEvenWithForgedQueryParameters() throws Exception {
        submit(); service.submit(user(1),11L,"fraud","Another reporter");
        mvc.perform(get("/api/reports/my").header("Authorization","Bearer reporter").param("reporterId","1"))
                .andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.items[0].reporterId").value(3));
        code(400,()->service.list(user(3),false,null,0,10000));
    }
    @Test void reviewerAndResolutionAreRecordedAndCannotBeOverwritten() {
        var r=submit(); service.review(user(4),r.id,"hide","Verified misleading listing");
        assertEquals(2,products.selectById(10L).getStatus());
        assertEquals(4L,reports.selectById(r.id).reviewerId);
        code(409,()->service.review(user(4),r.id,"dismiss","Try overwrite"));
    }
    @Test void moderationPreservesActiveOrderAndExpiryCannotRelistHiddenProduct() {
        var order=orderService.create(user(1),10L); var r=submit();
        service.review(user(4),r.id,"hide","Verified problematic listing");
        assertEquals(0,jdbc.queryForObject("SELECT status FROM orders WHERE id=?",Integer.class,order.getId()));
        assertTrue(orderService.expireUnpaidOrder(order.getId(),java.time.LocalDateTime.now().plusMinutes(1)));
        assertEquals(2,products.selectById(10L).getStatus());
    }
    @Test void upheldReportCannotBeBypassedByRelistingMarkingSoldOrBulkStatusChange() {
        var r=submit(); service.review(user(4),r.id,"hide","Verified misleading content");
        code(409,()->productService.changeStatus(10L,0));
        code(409,()->productService.markAsSold(10L));
        code(409,()->productService.changeStatuses(java.util.List.of(11L,10L),0));
        assertEquals(2,products.selectById(10L).getStatus());
        assertEquals(1,reports.selectById(r.id).status);
    }

    @Test void dismissedReportAllowsOrdinaryRelisting() {
        var r=submit();service.review(user(4),r.id,"dismiss","No evidence of violation");
        productService.changeStatus(10L,2);productService.changeStatus(10L,0);
        assertEquals(0,products.selectById(10L).getStatus());
    }

    @Test void failedAuditSaveRollsBackProductHiding() {
        var r=submit(); jdbc.execute("ALTER TABLE product_reports ADD CONSTRAINT reject_resolution CHECK(status=0)");
        assertThrows(RuntimeException.class,()->service.review(user(4),r.id,"hide","Verified problem"));
        assertEquals(0,products.selectById(10L).getStatus()); assertEquals(0,reports.selectById(r.id).status);
    }
    @Test void dismissedReportKeepsProductAndDeletedProductKeepsReportHistory() {
        var r=submit(); service.review(user(4),r.id,"dismiss","No evidence of violation");
        assertEquals(0,products.selectById(10L).getStatus());
        var second=service.submit(user(1),11L,"other","Problem description"); jdbc.update("DELETE FROM products WHERE id=11");
        service.review(user(4),second.id,"hide","Listing already removed"); assertNotNull(reports.selectById(second.id));
    }
    @Test void concurrentDuplicatesCannotCreateTwoReports() throws Exception {
        var pool=Executors.newFixedThreadPool(2); var start=new CountDownLatch(1);
        Callable<Boolean> task=()->{ start.await(); try { submit(); return true; } catch(OrderOperationException e) { assertEquals(409,e.getCode()); return false; } };
        try { var a=pool.submit(task); var b=pool.submit(task); start.countDown(); assertNotEquals(a.get(10,TimeUnit.SECONDS),b.get(10,TimeUnit.SECONDS)); }
        finally { pool.shutdownNow(); }
        assertEquals(1L,reports.selectCount(null));
    }
    @Test void oldDatabaseWithoutReportTableGetsClearAvailabilityError() {
        jdbc.execute("DROP TABLE product_reports");
        var fresh=new ReportService(reports,products,jdbc,users);
        code(503,()->fresh.list(user(3),false,null,1,10));
    }
    @Test void hiddenOrDisabledSellerContentCannotBeExtractedThroughReportSubmission() {
        jdbc.update("UPDATE products SET status=2 WHERE id=10");
        code(404,this::submit);
        jdbc.update("UPDATE products SET status=0 WHERE id=10");jdbc.update("UPDATE users SET status=0 WHERE id=2");
        code(404,this::submit);
        assertEquals(0L,reports.selectCount(null));
    }
}

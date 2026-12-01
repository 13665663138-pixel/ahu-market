package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.campussecondhand.controller.FavoriteController;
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
import org.springframework.http.MediaType;
import javax.sql.DataSource;
import java.util.Optional;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringJUnitConfig(FavoriteSafetyTest.Config.class)
class FavoriteSafetyTest {
    @Configuration @EnableTransactionManagement @MapperScan(basePackageClasses=FavoriteRepository.class)
    @Import({FavoriteService.class,FavoriteController.class})
    static class Config {
        @Bean DataSource dataSource() { return new DriverManagerDataSource("jdbc:h2:mem:favorite_safety;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000","sa",""); }
        @Bean DataSourceTransactionManager transactionManager(DataSource source) { return new DataSourceTransactionManager(source); }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource source) throws Exception {
            var c=new MybatisConfiguration(); c.setMapUnderscoreToCamelCase(true);
            var f=new MybatisSqlSessionFactoryBean(); f.setDataSource(source); f.setConfiguration(c); return f.getObject();
        }
        @Bean JdbcTemplate jdbcTemplate(DataSource source) { return new JdbcTemplate(source); }
        @Bean CurrentUserService currentUserService() { return mock(CurrentUserService.class); }
    }
    @Autowired FavoriteService service;
    @Autowired FavoriteRepository favorites;
    @Autowired UserRepository users;
    @Autowired CurrentUserService currentUser;
    @Autowired FavoriteController controller;
    @Autowired JdbcTemplate jdbc;
    private MockMvc mvc;
    @BeforeEach void setup() throws Exception {
        try(var c=jdbc.getDataSource().getConnection()) { assertTrue(c.getMetaData().getURL().startsWith("jdbc:h2:mem:favorite_safety")); }
        jdbc.execute("DROP ALL OBJECTS");
        new ResourceDatabasePopulator(new FileSystemResource("../../deployment/schema.sql")).execute(jdbc.getDataSource());
        jdbc.execute("INSERT INTO users(id,username,email,password) VALUES(1,'buyer','b@example.invalid','test-only'),(2,'seller','s@example.invalid','test-only'),(3,'other','o@example.invalid','test-only')");
        jdbc.execute("INSERT INTO products(id,user_id,title,price) VALUES(10,2,'Test book',10.00)");
        reset(currentUser);
        when(currentUser.find("Bearer buyer")).thenAnswer(inv->Optional.of(users.selectById(1L)));
        mvc=MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }
    @Test void clientCannotForgeOwnerIdOrCreationTime() throws Exception {
        mvc.perform(post("/api/favorites").header("Authorization","Bearer buyer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":99,\"userId\":3,\"productId\":10,\"createdTime\":\"2000-01-01T00:00:00\"}"))
                .andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data.userId").value(1));
        var saved=favorites.selectList(null).get(0); assertNotEquals(99L,saved.getId()); assertTrue(saved.getCreatedTime().getYear()>2000);
    }
    @Test void repeatedAndConcurrentAddsOnlyCreateOneFavorite() throws Exception {
        var pool=Executors.newFixedThreadPool(2); var start=new CountDownLatch(1);
        Callable<Long> task=()->{start.await();return service.add(users.selectById(1L),10L).getId();};
        try {var a=pool.submit(task); var b=pool.submit(task);start.countDown();assertEquals(a.get(10,TimeUnit.SECONDS),b.get(10,TimeUnit.SECONDS));}
        finally {pool.shutdownNow();}
        assertEquals(1L,favorites.selectCount(null));
    }
    @Test void listingIncludesProductAndDeletedProductDoesNotEraseFavorite() throws Exception {
        service.add(users.selectById(1L),10L);
        mvc.perform(get("/api/favorites/my").header("Authorization","Bearer buyer"))
                .andExpect(jsonPath("$.data[0].product.title").value("Test book"));
        jdbc.update("DELETE FROM products WHERE id=10");
        mvc.perform(get("/api/favorites/my").header("Authorization","Bearer buyer"))
                .andExpect(jsonPath("$.data[0].product").isEmpty());
        assertEquals(1L,favorites.selectCount(null));
    }
    @Test void cannotRemoveSomeoneElsesFavoriteAndOwnRemovalPersists() throws Exception {
        var other=service.add(users.selectById(3L),10L);
        mvc.perform(delete("/api/favorites/"+other.getId()).header("Authorization","Bearer buyer")).andExpect(jsonPath("$.code").value(403));
        var own=service.add(users.selectById(1L),10L);
        mvc.perform(delete("/api/favorites/"+own.getId()).header("Authorization","Bearer buyer")).andExpect(jsonPath("$.code").value(200));
        assertNotNull(favorites.selectById(other.getId())); assertNull(favorites.selectById(own.getId()));
    }
    @Test void nonexistentProductAndDisabledUserCannotCreateFavorite() {
        assertEquals(404,assertThrows(OrderOperationException.class,()->service.add(users.selectById(1L),999L)).getCode());
        User disabled=users.selectById(1L);disabled.setStatus(0);
        assertEquals(401,assertThrows(OrderOperationException.class,()->service.add(disabled,10L)).getCode());
        assertEquals(0L,favorites.selectCount(null));
    }
    @Test void hiddenProductRemainsBookmarkedWithoutExposingHiddenContent() throws Exception {
        service.add(users.selectById(1L),10L);jdbc.update("UPDATE products SET status=2 WHERE id=10");
        mvc.perform(get("/api/favorites/my").header("Authorization","Bearer buyer"))
                .andExpect(jsonPath("$.data[0].product").isEmpty());
        assertEquals(1L,favorites.selectCount(null));
    }
}

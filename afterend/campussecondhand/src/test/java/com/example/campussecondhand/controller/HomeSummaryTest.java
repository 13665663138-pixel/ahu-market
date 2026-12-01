package com.example.campussecondhand.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.ProductRepository;
import com.example.campussecondhand.service.CurrentUserService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.sql.DataSource;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringJUnitConfig(HomeSummaryTest.Config.class)
class HomeSummaryTest {
    @Configuration
    @MapperScan(basePackageClasses = ProductRepository.class)
    @Import(HomeController.class)
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:home_summary;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource source) throws Exception {
            var factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setConfiguration(new MybatisConfiguration());
            return factory.getObject();
        }
        @Bean JdbcTemplate jdbcTemplate(DataSource source) { return new JdbcTemplate(source); }
        @Bean CurrentUserService currentUserService() { return mock(CurrentUserService.class); }
    }

    @Autowired HomeController controller;
    @Autowired CurrentUserService currentUser;
    @Autowired JdbcTemplate jdbc;
    private MockMvc mvc;

    @BeforeEach void setup() throws Exception {
        try (var connection = jdbc.getDataSource().getConnection()) {
            assertTrue(connection.getMetaData().getURL().startsWith("jdbc:h2:mem:home_summary"));
        }
        jdbc.execute("DROP ALL OBJECTS");
        jdbc.execute("CREATE TABLE users(id BIGINT PRIMARY KEY,status INT,deleted INT)");
        jdbc.execute("INSERT INTO users VALUES(1,1,0),(2,1,0),(3,1,0)");
        jdbc.execute("CREATE TABLE products(id BIGINT PRIMARY KEY,user_id BIGINT,status INT)");
        jdbc.execute("CREATE TABLE orders(id BIGINT PRIMARY KEY,buyer_id BIGINT,seller_id BIGINT,status INT)");
        jdbc.execute("CREATE TABLE messages(id BIGINT PRIMARY KEY,sender_id BIGINT,receiver_id BIGINT,is_read INT)");
        reset(currentUser);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private void login(long id) {
        var user = new User(); user.setId(id);
        when(currentUser.find("Bearer valid")).thenReturn(Optional.of(user));
    }

    @Test void unauthenticatedRequestsCannotReadPersonalCounts() throws Exception {
        mvc.perform(get("/api/home/summary")).andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test void emptyDatabaseReturnsRealZeroCounts() throws Exception {
        login(1L);
        mvc.perform(get("/api/home/summary").header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.data.availableProducts").value(0))
                .andExpect(jsonPath("$.data.tradingProducts").value(0))
                .andExpect(jsonPath("$.data.completedOrders").value(0))
                .andExpect(jsonPath("$.data.myOngoingOrders").value(0))
                .andExpect(jsonPath("$.data.unreadMessages").value(0));
    }

    @Test void filtersStatusesAndCountsOnlyCurrentUsersOrdersAndUnreadInbox() throws Exception {
        login(1L);
        jdbc.execute("INSERT INTO products VALUES(1,1,0),(2,2,0),(3,1,1),(4,1,2),(5,1,3)");
        jdbc.execute("INSERT INTO orders VALUES(1,1,2,0),(2,2,1,1),(3,1,2,2),(4,1,2,3),(5,1,2,4),(6,2,3,0),(7,2,3,3)");
        jdbc.execute("INSERT INTO messages VALUES(1,2,1,0),(2,2,1,1),(3,1,2,0)");
        mvc.perform(get("/api/home/summary").header("Authorization", "Bearer valid").param("userId", "2"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.availableProducts").value(2))
                .andExpect(jsonPath("$.data.tradingProducts").value(1))
                .andExpect(jsonPath("$.data.completedOrders").value(2))
                .andExpect(jsonPath("$.data.myAvailableProducts").value(1))
                .andExpect(jsonPath("$.data.myOngoingOrders").value(3))
                .andExpect(jsonPath("$.data.myCompletedOrders").value(1))
                .andExpect(jsonPath("$.data.unreadMessages").value(1));
    }

    @Test void statisticsReflectNewRecordsAndUpdates() throws Exception {
        login(1L);
        jdbc.execute("INSERT INTO products VALUES(1,1,0)");
        mvc.perform(get("/api/home/summary").header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.data.myAvailableProducts").value(1));
        jdbc.execute("UPDATE products SET status=3 WHERE id=1");
        mvc.perform(get("/api/home/summary").header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.data.myAvailableProducts").value(0))
                .andExpect(jsonPath("$.data.tradingProducts").value(1));
    }
}

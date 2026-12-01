package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.campussecondhand.controller.AuthController;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.exception.GlobalExceptionHandler;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.service.impl.UserServiceImpl;
import com.example.campussecondhand.util.JwtUtil;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringJUnitConfig(PasswordResetFlowTest.Config.class)
class PasswordResetFlowTest {
    @Configuration
    @MapperScan(basePackageClasses = UserRepository.class)
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:password_reset;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000", "sa", "");
        }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource source) throws Exception {
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true);
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setConfiguration(configuration);
            return factory.getObject();
        }
        @Bean JdbcTemplate jdbcTemplate(DataSource source) { return new JdbcTemplate(source); }
    }

    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    private static final String EMAIL = "student@example.invalid";
    private final PasswordEncoder passwords = new BCryptPasswordEncoder(4);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-20T00:00:00Z"), ZoneOffset.UTC);
    private JwtUtil jwt;
    private EmailService mail;
    private List<Runnable> tasks;
    private PasswordResetService service;
    private MockMvc mvc;

    @BeforeEach
    void setup() throws Exception {
        try (var connection = jdbc.getDataSource().getConnection()) {
            assertTrue(connection.getMetaData().getURL().startsWith("jdbc:h2:mem:password_reset"));
        }
        jdbc.execute("DROP ALL OBJECTS");
        jdbc.execute("""
                CREATE TABLE users (id BIGINT PRIMARY KEY, username VARCHAR(100), email VARCHAR(254),
                password VARCHAR(255), phone VARCHAR(32), avatar CLOB, status INT DEFAULT 1,
                role INT DEFAULT 0, created_time TIMESTAMP, updated_time TIMESTAMP, deleted INT DEFAULT 0)
                """);
        jdbc.update("INSERT INTO users(id,username,email,password) VALUES(7,'student',?,?)", EMAIL, passwords.encode("old-password"));
        jwt = new JwtUtil(Base64.getEncoder().encodeToString(new byte[64]), 3600, clock);
        mail = mock(EmailService.class);
        tasks = new CopyOnWriteArrayList<>();
        service = create(tasks::add, true);
        UserServiceImpl userService = new UserServiceImpl();
        ReflectionTestUtils.setField(userService, "userRepository", users);
        ReflectionTestUtils.setField(userService, "passwordEncoder", passwords);
        AuthController controller = new AuthController();
        ReflectionTestUtils.setField(controller, "attemptLimiter", new AuthAttemptLimiter());
        ReflectionTestUtils.setField(controller, "userService", userService);
        ReflectionTestUtils.setField(controller, "passwordEncoder", passwords);
        ReflectionTestUtils.setField(controller, "jwtUtil", jwt);
        ReflectionTestUtils.setField(controller, "passwordResetService", service);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private PasswordResetService create(Executor executor, boolean enabled) {
        return new PasswordResetService(users, passwords, jwt, mail, executor, enabled, "http://127.0.0.1:5173", clock);
    }
    private User user() { return users.selectById(7L); }
    private String linkToken() {
        service.request(EMAIL, "127.0.0.1");
        assertEquals(1, tasks.size());
        verifyNoInteractions(mail);
        tasks.remove(0).run();
        var body = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(mail).sendSimpleEmail(eq(EMAIL), anyString(), body.capture());
        String content = body.getValue();
        String prefix = "http://127.0.0.1:5173/reset-password#token=";
        assertTrue(content.contains(prefix));
        return content.substring(content.indexOf(prefix) + prefix.length()).split("\\s")[0];
    }
    private void expectCode(int code, Runnable operation) {
        assertEquals(code, assertThrows(PasswordResetService.ResetException.class, operation::run).getCode());
    }

    @Test void completeFlowChangesPasswordRejectsOldLoginAndRevokesSessions() throws Exception {
        String access = jwt.generateToken(user());
        String token = linkToken();
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"new-password\",\"confirmPassword\":\"new-password\"}"))
                .andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data").isEmpty());
        assertTrue(passwords.matches("new-password", user().getPassword()));
        assertTrue(new CurrentUserService(jwt, users).find("Bearer " + access).isEmpty());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"student\",\"password\":\"old-password\"}"))
                .andExpect(jsonPath("$.code").value(401));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"student\",\"password\":\"new-password\"}"))
                .andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data.user.password").doesNotExist());
        expectCode(400, () -> service.reset(token, "second-password", "second-password"));
        tasks.remove(0).run();
        verify(mail).sendSimpleEmail(eq(EMAIL), eq("校园二手平台：密码已修改"), argThat(body -> !body.contains("new-password")));
    }

    @Test void missingAndExistingAccountsGetIdenticalResponseAndDeferredLookup() throws Exception {
        var existing = mvc.perform(post("/api/auth/forgot-password").param("email", EMAIL))
                .andExpect(jsonPath("$.code").value(200)).andReturn().getResponse().getContentAsString();
        var missing = mvc.perform(post("/api/auth/forgot-password").param("email", "missing@example.invalid"))
                .andExpect(jsonPath("$.code").value(200)).andReturn().getResponse().getContentAsString();
        assertEquals(existing, missing);
        verifyNoInteractions(mail);
        assertEquals(2, tasks.size());
        tasks.get(1).run();
        verifyNoInteractions(mail);
    }

    @Test void disabledMailDoesNotPretendToSend() {
        expectCode(503, () -> create(tasks::add, false).request(EMAIL, "local"));
        assertTrue(tasks.isEmpty());
    }

    @Test void disabledDeletedAndAmbiguousAccountsReceiveNoMail() {
        jdbc.update("UPDATE users SET status=0 WHERE id=7");
        create(Runnable::run, true).request(EMAIL, "local");
        jdbc.update("UPDATE users SET status=1,deleted=1 WHERE id=7");
        create(Runnable::run, true).request(EMAIL, "local");
        jdbc.update("UPDATE users SET deleted=0 WHERE id=7");
        jdbc.update("INSERT INTO users(id,username,email,password) SELECT 8,'duplicate',email,password FROM users WHERE id=7");
        create(Runnable::run, true).request(EMAIL, "local");
        verifyNoInteractions(mail);
    }

    @Test void expiredTamperedAndLoginTokensCannotResetPassword() {
        String hash = user().getPassword();
        String reset = jwt.generatePasswordResetToken(user());
        JwtUtil later = new JwtUtil(Base64.getEncoder().encodeToString(new byte[64]), 3600,
                Clock.offset(clock, java.time.Duration.ofMinutes(16)));
        PasswordResetService expired = new PasswordResetService(users, passwords, later, mail,
                tasks::add, true, "http://127.0.0.1:5173", clock);
        expectCode(400, () -> expired.reset(reset, "new-password", "new-password"));
        expectCode(400, () -> service.reset(reset + "x", "new-password", "new-password"));
        expectCode(400, () -> service.reset(jwt.generateToken(user()), "new-password", "new-password"));
        assertEquals(hash, user().getPassword());
    }

    @Test void resetNeverChangesAnotherAccountOrOverwritesProfile() {
        String token = jwt.generatePasswordResetToken(user());
        jdbc.update("UPDATE users SET username='renamed',role=1,avatar='keep-avatar' WHERE id=7");
        service.reset(token, "new-password", "new-password");
        assertEquals("renamed", user().getUsername());
        assertEquals(1, user().getRole());
        assertEquals("keep-avatar", user().getAvatar());
    }

    @Test void changedEmailDisabledOrDeletedAccountCannotUseIssuedLink() {
        String token = jwt.generatePasswordResetToken(user());
        String hash = user().getPassword();
        jdbc.update("UPDATE users SET email='changed@example.invalid' WHERE id=7");
        expectCode(400, () -> service.reset(token, "new-password", "new-password"));
        jdbc.update("UPDATE users SET email=?,status=0 WHERE id=7", EMAIL);
        expectCode(400, () -> service.reset(token, "new-password", "new-password"));
        jdbc.update("UPDATE users SET status=1,deleted=1 WHERE id=7");
        expectCode(400, () -> service.reset(token, "new-password", "new-password"));
        assertEquals(hash, user().getPassword());
    }

    @Test void allOutstandingLinksBecomeInvalidAfterOneSucceeds() {
        String one = jwt.generatePasswordResetToken(user());
        String two = jwt.generatePasswordResetToken(user());
        service.reset(one, "new-password", "new-password");
        expectCode(400, () -> service.reset(two, "second-password", "second-password"));
    }

    @Test void simultaneousSubmissionsCanOnlySucceedOnce() throws Exception {
        String token = jwt.generatePasswordResetToken(user());
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) results.add(pool.submit(() -> {
                assertTrue(start.await(5, TimeUnit.SECONDS));
                try { service.reset(token, "new-password", "new-password"); return true; }
                catch (PasswordResetService.ResetException e) { assertEquals(400, e.getCode()); return false; }
            }));
            start.countDown();
            int successes = 0;
            for (var result : results) if (result.get(10, TimeUnit.SECONDS)) successes++;
            assertEquals(1, successes);
            assertTrue(passwords.matches("new-password", user().getPassword()));
        } finally { pool.shutdownNow(); }
    }

    @Test void samePasswordAndInvalidConfirmationDoNotConsumeLink() {
        String token = jwt.generatePasswordResetToken(user());
        expectCode(400, () -> service.reset(token, "old-password", "old-password"));
        expectCode(400, () -> service.reset(token, "new-password", "different"));
        expectCode(400, () -> service.reset(token, "12345", "12345"));
        expectCode(400, () -> service.reset(token, "中".repeat(25), "中".repeat(25)));
        service.reset(token, "new-password", "new-password");
    }

    @Test void repeatedEmailAndIpRequestsAreLimitedEvenForMissingAccounts() {
        service.request("missing@example.invalid", "same-ip");
        expectCode(429, () -> service.request("MISSING@example.invalid", "another-ip"));
        for (int i = 0; i < 4; i++) service.request("missing" + i + "@example.invalid", "same-ip");
        expectCode(429, () -> service.request("last@example.invalid", "same-ip"));
    }

    @Test void saturatedMailQueueReturnsRetryErrorAndDoesNotChangePassword() {
        String hash = user().getPassword();
        PasswordResetService saturated = create(task -> { throw new RejectedExecutionException(); }, true);
        expectCode(429, () -> saturated.request(EMAIL, "local"));
        assertEquals(hash, user().getPassword());
    }

    @Test void emailCooldownAndHourlyQuotaExpireWithoutExtendingBlockedRequests() {
        var millis = new java.util.concurrent.atomic.AtomicLong(clock.millis());
        Clock mutable = new Clock() {
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return Instant.ofEpochMilli(millis.get()); }
        };
        PasswordResetService limited = new PasswordResetService(users, passwords, jwt, mail,
                tasks::add, true, "http://127.0.0.1:5173", mutable);
        limited.request(EMAIL, "local");
        expectCode(429, () -> limited.request(EMAIL, "local"));
        for (int i = 0; i < 4; i++) {
            millis.addAndGet(60_001);
            limited.request(EMAIL, "local");
        }
        millis.addAndGet(60_001);
        expectCode(429, () -> limited.request(EMAIL, "local"));
        millis.set(clock.millis() + 3_600_001);
        limited.request(EMAIL, "local");
    }

    @Test void mailFailureDoesNotChangePasswordOrBreakResetAfterCommit() {
        String hash = user().getPassword();
        doThrow(new org.springframework.mail.MailSendException("test only")).when(mail).sendSimpleEmail(anyString(), anyString(), anyString());
        create(Runnable::run, true).request(EMAIL, "local");
        assertEquals(hash, user().getPassword());
        create(Runnable::run, true).reset(jwt.generatePasswordResetToken(user()), "new-password", "new-password");
        assertTrue(passwords.matches("new-password", user().getPassword()));
    }

    @Test void invalidEmailsAndUnsafeOriginsAreRejected() {
        expectCode(400, () -> service.request("invalid", "local"));
        expectCode(400, () -> service.request("test@example.invalid\r\nBcc:someone@example.invalid", "local"));
        assertThrows(IllegalArgumentException.class, () -> new PasswordResetService(users, passwords, jwt, mail,
                tasks::add, true, "http://untrusted.example", clock));
        assertThrows(IllegalArgumentException.class, () -> new PasswordResetService(users, passwords, jwt, mail,
                tasks::add, true, "https://trusted.example@evil.example/?redirect=x", clock));
    }
}

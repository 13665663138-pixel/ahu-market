package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.util.JwtUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.regex.Pattern;

@Service
public class PasswordResetService {
    public static final String ACCEPTED = "如果该邮箱已注册且账号可用，将收到重置邮件；请检查收件箱和垃圾邮件。";
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtUtil jwt;
    private final EmailService mail;
    private final Executor executor;
    private final boolean enabled;
    private final String resetPage;
    private final Clock clock;
    // One backend instance today. Move this bounded limiter to shared storage before scaling out.
    private final Map<String, ArrayDeque<Long>> attempts = new HashMap<>();

    @Autowired
    public PasswordResetService(UserRepository users, PasswordEncoder passwords, JwtUtil jwt,
            EmailService mail, @Qualifier("passwordResetExecutor") Executor executor,
            @Value("${app.password-reset.enabled:false}") boolean enabled,
            @Value("${app.frontend-base-url:http://127.0.0.1:5173}") String frontend) {
        this(users, passwords, jwt, mail, executor, enabled, frontend, Clock.systemUTC());
    }

    public PasswordResetService(UserRepository users, PasswordEncoder passwords, JwtUtil jwt,
            EmailService mail, Executor executor, boolean enabled, String frontend, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.jwt = jwt;
        this.mail = mail;
        this.executor = executor;
        this.enabled = enabled;
        this.clock = clock;
        URI uri = URI.create(frontend);
        boolean localHttp = "http".equals(uri.getScheme()) &&
                ("127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost()));
        if ((!"https".equals(uri.getScheme()) && !localHttp) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || (uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath()))) {
            throw new IllegalArgumentException("Frontend base URL must be a trusted HTTPS origin or local HTTP origin");
        }
        resetPage = frontend.replaceAll("/$", "") + "/reset-password";
    }

    public void request(String email, String address) {
        if (email == null || email.length() > 254 || !EMAIL.matcher(email.trim()).matches())
            throw new ResetException(400, "请输入有效的注册邮箱");
        if (!enabled) throw new ResetException(503, "找回密码邮件尚未启用，请联系网站管理员");
        String normalized = email.trim();
        rateLimit(normalized, address == null ? "unknown" : address);
        try {
            // Both existing and missing accounts are processed off the request thread.
            executor.execute(() -> sendResetMail(normalized));
        } catch (RejectedExecutionException e) {
            throw new ResetException(429, "请求较多，请稍后重试");
        }
    }

    private void sendResetMail(String email) {
        try {
            var matches = users.selectList(new QueryWrapper<User>().eq("email", email)
                    .eq("status", 1).eq("deleted", 0));
            // Ambiguous legacy email addresses must not select an arbitrary account.
            if (matches.size() != 1) return;
            User user = matches.get(0);
            if (user.getPassword() == null || user.getPassword().isBlank()) return;
            String token = jwt.generatePasswordResetToken(user);
            // URL fragment is not sent to web server access logs or HTTP referrers.
            mail.sendSimpleEmail(user.getEmail(), "校园二手平台：重置密码",
                    "你申请了重置校园二手平台的登录密码。请在15分钟内打开以下链接：\n\n"
                            + resetPage + "#token=" + token
                            + "\n\n修改密码后，所有旧登录状态和重置链接将失效。"
                            + "\n如果这不是你的操作，请忽略本邮件；你的密码不会因此改变。");
        } catch (Exception e) {
            // Do not log SMTP exceptions: they can contain addresses, credentials, or reset links.
            log.warn("Password reset email task failed; check local mail configuration.");
        }
    }

    public void reset(String token, String password, String confirmation) {
        if (password == null || password.length() < 6 || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResetException(400, "密码至少6位，且UTF-8长度不能超过72字节");
        if (!password.equals(confirmation)) throw new ResetException(400, "两次输入的密码不一致");
        if (token == null || token.length() > 2048) throw invalidLink();
        Long id = jwt.getUserIdFromPasswordResetToken(token);
        User user = id == null ? null : users.selectById(id);
        if (!OrderService.isActive(user) || !jwt.matchesPasswordResetToken(token, user)) throw invalidLink();
        if (passwords.matches(password, user.getPassword()))
            throw new ResetException(400, "新密码不能与原密码相同");
        String encoded = passwords.encode(password);
        // Compare-and-set: concurrent requests or a concurrent account change cannot reuse the link.
        int updated = users.update(null, new UpdateWrapper<User>()
                .eq("id", id).eq("password", user.getPassword()).eq("email", user.getEmail())
                .eq("status", 1).eq("deleted", 0)
                .set("password", encoded).set("updated_time", LocalDateTime.now(clock)));
        if (updated != 1) throw invalidLink();
        try {
            executor.execute(() -> {
                try {
                    mail.sendSimpleEmail(user.getEmail(), "校园二手平台：密码已修改",
                            "你的校园二手平台密码已修改，所有旧登录状态已失效。"
                                    + "\n如果这不是你的操作，请立即通过网站找回密码并联系管理员。");
                } catch (Exception e) {
                    log.warn("Password change notification could not be sent.");
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("Password change notification queue is full.");
        }
    }

    private ResetException invalidLink() { return new ResetException(400, "重置链接无效、已过期或已使用，请重新申请"); }

    private synchronized void rateLimit(String email, String address) {
        long now = clock.millis();
        long hourAgo = now - 3_600_000;
        attempts.values().forEach(queue -> { while (!queue.isEmpty() && queue.peekFirst() <= hourAgo) queue.removeFirst(); });
        attempts.values().removeIf(ArrayDeque::isEmpty);
        String emailKey = "mail:" + digest(email.toLowerCase(Locale.ROOT));
        String ipKey = "ip:" + digest(address);
        String[] keys = {emailKey, ipKey, "global"};
        for (String key : keys) {
            ArrayDeque<Long> queue = attempts.get(key);
            if (queue == null) continue;
            long minuteCount = queue.stream().filter(t -> t > now - 60_000).count();
            int minuteLimit = key.equals(emailKey) ? 1 : key.equals(ipKey) ? 5 : 30;
            int hourLimit = key.equals(emailKey) ? 5 : key.equals(ipKey) ? 30 : 300;
            if (minuteCount >= minuteLimit || queue.size() >= hourLimit)
                throw new ResetException(429, "请求过于频繁，请稍后再试");
        }
        if (attempts.size() > 10_000) throw new ResetException(429, "请求较多，请稍后重试");
        for (String key : keys) attempts.computeIfAbsent(key, ignored -> new ArrayDeque<>()).addLast(now);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public static class ResetException extends RuntimeException {
        private final int code;
        public ResetException(int code, String message) { super(message); this.code = code; }
        public int getCode() { return code; }
    }
}

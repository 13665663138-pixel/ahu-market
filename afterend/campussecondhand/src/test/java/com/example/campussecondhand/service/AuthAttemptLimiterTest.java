package com.example.campussecondhand.service;
import com.example.campussecondhand.exception.OrderOperationException;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;

class AuthAttemptLimiterTest {
    @Test void repeatedLoginIsLimitedWithoutLockingAnotherUserOrSource() {
        var limiter=new AuthAttemptLimiter();
        for(int i=0;i<10;i++)limiter.login("source-a","student");
        assertEquals(429,assertThrows(OrderOperationException.class,()->limiter.login("source-a","STUDENT")).getCode());
        assertDoesNotThrow(()->limiter.login("source-a","another"));
        assertDoesNotThrow(()->limiter.login("source-b","student"));
    }
    @Test void blockedAttemptsDoNotExtendTheCooldown() {
        var millis=new AtomicLong(Instant.parse("2026-01-01T00:00:00Z").toEpochMilli());
        Clock clock=new Clock() {
            public ZoneId getZone(){return ZoneOffset.UTC;}
            public Clock withZone(ZoneId zone){return this;}
            public Instant instant(){return Instant.ofEpochMilli(millis.get());}
        };
        var limiter=new AuthAttemptLimiter(clock);
        for(int i=0;i<10;i++)limiter.login("source","student");
        millis.addAndGet(300000);
        assertThrows(OrderOperationException.class,()->limiter.login("source","student"));
        millis.addAndGet(300001);
        assertDoesNotThrow(()->limiter.login("source","student"));
    }
    @Test void signupFloodIsLimitedSeparatelyFromLogin() {
        var limiter=new AuthAttemptLimiter();
        for(int i=0;i<100;i++)limiter.register("source");
        assertEquals(429,assertThrows(OrderOperationException.class,()->limiter.register("source")).getCode());
        assertDoesNotThrow(()->limiter.login("source","student"));
    }
}

package com.example.campussecondhand.service;

import com.example.campussecondhand.exception.OrderOperationException;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Bounded single-instance limits. No passwords, raw usernames, or raw addresses are stored. */
@Component
public class AuthAttemptLimiter {
    private final Clock clock;
    private final Map<String,ArrayDeque<Long>> attempts=new HashMap<>();
    private long lastCleanup;
    public AuthAttemptLimiter() { this(Clock.systemUTC()); }
    public AuthAttemptLimiter(Clock clock) { this.clock=clock; }
    public synchronized void login(String address,String username) {
        String source=hash(String.valueOf(address));
        String account=hash((username==null?"":username.substring(0,Math.min(username.length(),100))).toLowerCase(Locale.ROOT));
        check(new String[]{"login-ip:"+source,"login-account:"+source+":"+account},new int[]{120,10},new long[]{60_000,600_000});
    }
    public synchronized void register(String address) {
        check(new String[]{"register-ip:"+hash(String.valueOf(address))},new int[]{100},new long[]{3_600_000});
    }
    private void check(String[] keys,int[] limits,long[] windows) {
        long now=clock.millis();
        if(now-lastCleanup>=60_000) {
            attempts.entrySet().removeIf(entry->{
                long window=entry.getKey().startsWith("login-ip:")?60_000:entry.getKey().startsWith("login-account:")?600_000:3_600_000;
                var queue=entry.getValue();while(!queue.isEmpty()&&queue.peekFirst()<=now-window)queue.removeFirst();
                return queue.isEmpty();
            });
            lastCleanup=now;
        }
        long additions=Arrays.stream(keys).filter(key->!attempts.containsKey(key)).count();
        if(attempts.size()+additions>20_000)throw blocked();
        for(int i=0;i<keys.length;i++) {
            var queue=attempts.get(keys[i]);
            if(queue!=null) {
                long cutoff=now-windows[i];
                while(!queue.isEmpty()&&queue.peekFirst()<=cutoff)queue.removeFirst();
                if(queue.size()>=limits[i])throw blocked();
            }
        }
        for(String key:keys)attempts.computeIfAbsent(key,k->new ArrayDeque<>()).addLast(now);
    }
    private static OrderOperationException blocked() {return new OrderOperationException(429,"请求过于频繁，请稍后再试");}
    private static String hash(String value) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
}

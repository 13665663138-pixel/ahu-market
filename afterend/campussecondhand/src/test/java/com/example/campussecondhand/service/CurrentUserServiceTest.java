package com.example.campussecondhand.service;

import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CurrentUserServiceTest {
    @Mock private UserRepository users;
    private JwtUtil jwt;
    private CurrentUserService service;
    private User user;
    private String token;

    @BeforeEach
    void setUp() {
        byte[] bytes = new byte[64];
        Arrays.fill(bytes, (byte) 3);
        jwt = new JwtUtil(Base64.getEncoder().encodeToString(bytes), 60,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        service = new CurrentUserService(jwt, users);
        user = new User();
        user.setId(7L);
        user.setUsername("student");
        user.setPassword("test-only-bcrypt-hash");
        token = jwt.generateToken(user);
    }

    @Test
    void passwordChangeRevokesPreviousSession() {
        when(users.selectById(7L)).thenReturn(user);
        assertTrue(service.find("Bearer " + token).isPresent());
        user.setPassword("new-test-only-bcrypt-hash");
        assertTrue(service.find("Bearer " + token).isEmpty());
        assertTrue(service.find("Bearer " + jwt.generateToken(user)).isPresent());
    }

    @Test
    void passwordResetLinkCannotBeUsedAsLoginSession() {
        assertTrue(service.find("Bearer " + jwt.generatePasswordResetToken(user)).isEmpty());
        verifyNoInteractions(users);
    }

    @Test
    void validSessionLoadsCurrentAccountByImmutableId() {
        when(users.selectById(7L)).thenReturn(user);
        assertSame(user, service.find("Bearer " + token).orElseThrow());
        verify(users, never()).findByUsername(anyString());
    }

    @Test
    void renamedAccountKeepsItsSession() {
        user.setUsername("new-name");
        when(users.selectById(7L)).thenReturn(user);
        assertEquals("new-name", service.find("Bearer " + token).orElseThrow().getUsername());
    }

    @Test
    void reusingOldUsernameCannotCaptureAnOldSession() {
        when(users.selectById(7L)).thenReturn(null);
        assertTrue(service.find("Bearer " + token).isEmpty());
        verify(users, never()).findByUsername(anyString());
    }

    @Test
    void disabledAccountIsRejectedWhileItsTokenIsStillCryptographicallyValid() {
        user.setStatus(0);
        when(users.selectById(7L)).thenReturn(user);
        assertTrue(jwt.validateToken(token));
        assertTrue(service.find("Bearer " + token).isEmpty());
    }

    @Test
    void deletedAccountIsRejected() {
        user.setDeleted(1);
        when(users.selectById(7L)).thenReturn(user);
        assertTrue(service.find("Bearer " + token).isEmpty());
    }

    @Test
    void currentRoleIsReadFromDatabase() {
        user.setRole(1);
        token = jwt.generateToken(user);
        user.setRole(0);
        when(users.selectById(7L)).thenReturn(user);
        assertEquals(0, service.find("Bearer " + token).orElseThrow().getRole());
    }

    @Test
    void missingMalformedOrUnsignedCredentialsNeverQueryDatabase() {
        assertTrue(service.find(null).isEmpty());
        assertTrue(service.find("Basic " + token).isEmpty());
        assertTrue(service.find("Bearer ").isEmpty());
        assertTrue(service.find("Bearer invalid").isEmpty());
        verifyNoInteractions(users);
    }
}

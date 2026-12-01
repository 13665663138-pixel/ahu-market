package com.example.campussecondhand.controller;

import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.service.UserService;
import com.example.campussecondhand.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@ExtendWith(MockitoExtension.class)
class AuthSessionTest {
    @Mock private UserService users;
    @Mock private PasswordEncoder passwords;
    @Mock private JwtUtil jwt;
    @Mock private com.example.campussecondhand.service.AuthAttemptLimiter attemptLimiter;
    @InjectMocks private AuthController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() { mvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new com.example.campussecondhand.exception.GlobalExceptionHandler()).build(); }

    private User account() {
        User user = new User();
        user.setId(7L);
        user.setUsername("student");
        user.setPassword("test-only-encoded-password");
        when(users.findByUsername("student")).thenReturn(Optional.of(user));
        return user;
    }

    private void loginExpecting(int code) throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"student\",\"password\":\"test-only-password\"}"))
                .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void invalidRegistrationReportsValidationErrorWithoutCallingUserService() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"ab\",\"email\":\"invalid\",\"password\":\"123\",\"confirmPassword\":\"123\"}"))
                .andExpect(jsonPath("$.code").value(400));
        verifyNoInteractions(users);
    }

    @Test
    void repeatedLoginReturnsBusiness429() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(controller,"attemptLimiter",new com.example.campussecondhand.service.AuthAttemptLimiter());
        for(int i=0;i<10;i++)loginExpecting(401);
        loginExpecting(429);
    }

    @Test
    void disabledAccountCannotGetToken() throws Exception {
        account().setStatus(0);
        loginExpecting(403);
        verifyNoInteractions(jwt, passwords);
    }

    @Test
    void deletedAccountCannotGetToken() throws Exception {
        account().setDeleted(1);
        loginExpecting(403);
        verifyNoInteractions(jwt, passwords);
    }

    @Test
    void wrongPasswordCannotGetToken() throws Exception {
        account();
        loginExpecting(401);
        verifyNoInteractions(jwt);
    }

    @Test
    void validLoginGeneratesTokenFromAccountIdentityAndHidesPassword() throws Exception {
        User user = account();
        when(passwords.matches("test-only-password", user.getPassword())).thenReturn(true);
        when(jwt.generateToken(user)).thenReturn("test-only-token");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"student\",\"password\":\"test-only-password\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").value("test-only-token"))
                .andExpect(jsonPath("$.data.user.id").value(7))
                .andExpect(jsonPath("$.data.user.password").doesNotExist());
        verify(jwt).generateToken(user);
    }
}

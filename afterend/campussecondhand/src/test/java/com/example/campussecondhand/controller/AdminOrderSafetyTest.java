package com.example.campussecondhand.controller;

import com.example.campussecondhand.entity.Order;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.exception.GlobalExceptionHandler;
import com.example.campussecondhand.exception.OrderOperationException;
import com.example.campussecondhand.repository.OrderRepository;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.service.OrderService;
import com.example.campussecondhand.util.JwtUtil;
import com.example.campussecondhand.service.CurrentUserService;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;



import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@ExtendWith(MockitoExtension.class)
class AdminOrderSafetyTest {
    @Mock private UserRepository userRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private OrderService orderService;
    @Mock private JwtUtil jwtUtil;
    @InjectMocks private AdminController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "currentUserService", new CurrentUserService(jwtUtil, userRepository));
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private User currentUser(int role) {
        User user = new User();
        user.setId(9L);
        user.setRole(role);
        when(jwtUtil.getUserIdFromToken("token")).thenReturn(9L);
        lenient().when(jwtUtil.hasCurrentCredentials(eq("token"), any(User.class))).thenReturn(true);
        when(userRepository.selectById(9L)).thenReturn(user);
        return user;
    }

    @Test
    void invalidAccountStatusAndSelfDisablingAreRejected() throws Exception {
        currentUser(1);
        mvc.perform(put("/api/admin/users/1/status").header("Authorization","Bearer token")
                .contentType(MediaType.APPLICATION_JSON).content("2")).andExpect(jsonPath("$.code").value(400));
        mvc.perform(put("/api/admin/users/9/status").header("Authorization","Bearer token")
                .contentType(MediaType.APPLICATION_JSON).content("0")).andExpect(jsonPath("$.code").value(400));
        verify(userRepository,never()).updateById(any());
        verify(userRepository,never()).update(any(),any());
    }

    @Test
    @SuppressWarnings({"unchecked","rawtypes"})
    void statusChangeDoesNotWritePasswordRoleOrProfileFromStaleEntity() throws Exception {
        currentUser(1);User target=new User();target.setId(1L);target.setPassword("stale-test-hash");
        when(userRepository.selectById(1L)).thenReturn(target);
        when(userRepository.update(isNull(),any())).thenReturn(1);
        mvc.perform(put("/api/admin/users/1/status").header("Authorization","Bearer token")
                .contentType(MediaType.APPLICATION_JSON).content("0")).andExpect(jsonPath("$.code").value(200));
        var capture=org.mockito.ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper.class);
        verify(userRepository).update(isNull(),capture.capture());
        String fields=capture.getValue().getSqlSet();
        assertTrue(fields.startsWith("status="));
        assertFalse(fields.contains("password"));assertFalse(fields.contains("role"));assertFalse(fields.contains("email"));
        verify(userRepository,never()).updateById(any());
    }

    @Test
    void removedAdminRoleTakesEffectWithoutWaitingForTokenExpiry() throws Exception {
        currentUser(0);
        mvc.perform(get("/api/admin/orders").header("Authorization", "Bearer token"))
                .andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void disabledAdminCannotReadOrders() throws Exception {
        currentUser(1).setStatus(0);
        mvc.perform(get("/api/admin/orders").header("Authorization", "Bearer token"))
                .andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void deletedAdminCannotReadOrders() throws Exception {
        currentUser(1).setDeleted(1);
        mvc.perform(get("/api/admin/orders").header("Authorization", "Bearer token"))
                .andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void adminStatusChangesUseTheSameOrderRules() throws Exception {
        User actor = currentUser(1);
        when(orderService.changeStatus(actor, 7L, 1))
                .thenThrow(new OrderOperationException(400, "付款状态由支付服务确认"));
        mvc.perform(put("/api/admin/orders/7/status").header("Authorization", "Bearer token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"1\"}"))
                .andExpect(jsonPath("$.code").value(400));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void adminCannotDeleteTransactionHistory() throws Exception {
        currentUser(1);
        when(orderRepository.selectById(7L)).thenReturn(new Order());
        mvc.perform(delete("/api/admin/orders/7").header("Authorization", "Bearer token"))
                .andExpect(jsonPath("$.code").value(400));
        verify(orderRepository, never()).deleteById(any(java.io.Serializable.class));
    }
}

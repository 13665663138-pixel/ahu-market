package com.example.campussecondhand.controller;

import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.CategoryRepository;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.util.JwtUtil;
import com.example.campussecondhand.service.CurrentUserService;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;



import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@ExtendWith(MockitoExtension.class)
class CategoryAuthorizationTest {
    @Mock private CategoryRepository categoryRepository;
    @Mock private UserRepository userRepository;
    @Mock private JwtUtil jwtUtil;
    @InjectMocks private CategoryController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "currentUserService", new CurrentUserService(jwtUtil, userRepository));
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private MockHttpServletRequestBuilder operation(String method) {
        return request(HttpMethod.valueOf(method), method.equals("POST") ? "/api/categories" : "/api/categories/7")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Books\"}");
    }

    private User login(int role) {
        User user = new User();
        user.setId(1L);
        user.setRole(role);
        when(jwtUtil.getUserIdFromToken("valid")).thenReturn(1L);
        lenient().when(jwtUtil.hasCurrentCredentials(eq("valid"), any(User.class))).thenReturn(true);
        when(userRepository.selectById(1L)).thenReturn(user);
        return user;
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void anonymousCannotChangeCategories(String method) throws Exception {
        mvc.perform(operation(method)).andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(categoryRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void ordinaryUserCannotChangeCategories(String method) throws Exception {
        login(0);
        mvc.perform(operation(method).header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(categoryRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void disabledAdminCannotChangeCategories(String method) throws Exception {
        login(1).setStatus(0);
        mvc.perform(operation(method).header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(categoryRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void deletedAdminCannotChangeCategories(String method) throws Exception {
        login(1).setDeleted(1);
        mvc.perform(operation(method).header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(categoryRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void activeAdminCanChangeCategories(String method) throws Exception {
        login(1);
        mvc.perform(operation(method).header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.code").value(200));
        assertFalse(mockingDetails(categoryRepository).getInvocations().isEmpty());
    }
}

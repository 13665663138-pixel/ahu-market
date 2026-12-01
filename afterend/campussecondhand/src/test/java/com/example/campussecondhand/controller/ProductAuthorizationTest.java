package com.example.campussecondhand.controller;

import com.example.campussecondhand.entity.Product;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.service.ProductService;
import com.example.campussecondhand.util.JwtUtil;
import com.example.campussecondhand.service.CurrentUserService;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;


import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@ExtendWith(MockitoExtension.class)
class ProductAuthorizationTest {
    @Mock private ProductService productService;
    @Mock private UserRepository userRepository;
    @Mock private JwtUtil jwtUtil;
    @InjectMocks private ProductController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "currentUserService", new CurrentUserService(jwtUtil, userRepository));
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void hiddenProductIsNotPubliclyReadableOrCountedAsViewed() throws Exception {
        Product product=product();product.setStatus(2);
        when(productService.findById(7L)).thenReturn(product);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/products/7"))
                .andExpect(jsonPath("$.code").value(404));
        verify(productService,never()).findByIdWithViewCount(any());
    }

    @Test
    void publicProductListDoesNotExposeSellersPrivateProfile() throws Exception {
        Product product=product();
        when(productService.findAllAvailable()).thenReturn(List.of(product));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/products/list"))
                .andExpect(jsonPath("$.data[0].userId").value(3))
                .andExpect(jsonPath("$.data[0].seller").doesNotExist());
        verifyNoInteractions(userRepository);
    }

    @Test
    void anonymousCannotEditProduct() throws Exception {
        mvc.perform(put("/api/products/update/7")
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Changed\"}"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(productService, userRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer invalid", "Basic invalid", "Bearer "})
    void invalidAuthorizationCannotEditProduct(String header) throws Exception {
        mvc.perform(put("/api/products/update/7").header("Authorization", header)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(productService, userRepository);
    }

    @Test
    void disabledOwnerCannotEditProduct() throws Exception {
        User user = loginUser(3L, 0);
        user.setStatus(0);
        mvc.perform(put("/api/products/update/7").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(productService);
    }

    @Test
    void deletedOwnerCannotEditProduct() throws Exception {
        User user = loginUser(3L, 0);
        user.setDeleted(1);
        mvc.perform(put("/api/products/update/7").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(productService);
    }

    @Test
    void anotherUserCannotEditProduct() throws Exception {
        loginUser(4L, 0);
        when(productService.findById(7L)).thenReturn(product());
        mvc.perform(put("/api/products/update/7").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Changed\"}"))
                .andExpect(jsonPath("$.code").value(403));
        verify(productService, never()).update(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/products/update/7", "/api/products/7"})
    void activeOwnerCanEditUsingBothRoutes(String route) throws Exception {
        loginUser(3L, 0);
        when(productService.findById(7L)).thenReturn(product());
        when(productService.update(any())).thenAnswer(invocation -> invocation.getArgument(0));
        mvc.perform(put(route).header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Changed\",\"userId\":999,\"status\":1}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.title").value("Changed"))
                .andExpect(jsonPath("$.data.userId").value(3))
                .andExpect(jsonPath("$.data.status").value(0));
        verify(productService).update(any());
    }

    @Test
    void anonymousCannotRunBulkImageMaintenance() throws Exception {
        mvc.perform(post("/api/products/update-images")
                .contentType(MediaType.APPLICATION_JSON).content("{\"imageNames\":[\"Cup\"]}"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(productService, userRepository);
    }

    @Test
    void ordinaryUserCannotRunBulkImageMaintenance() throws Exception {
        loginUser(3L, 0);
        mvc.perform(post("/api/products/update-images").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"imageNames\":[\"Cup\"]}"))
                .andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(productService);
    }

    @Test
    void disabledAdminCannotRunBulkImageMaintenance() throws Exception {
        User admin = loginUser(3L, 1);
        admin.setStatus(0);
        mvc.perform(post("/api/products/update-images").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"imageNames\":[\"Cup\"]}"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(productService);
    }

    @Test
    void oldBulkMaintenanceCannotMutateListingsEvenForAdmin() throws Exception {
        loginUser(3L, 1);
        mvc.perform(post("/api/products/update-images").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"imageNames\":[\"Cup\"]}"))
                .andExpect(jsonPath("$.code").value(410));
        verifyNoInteractions(productService);
    }

    private User loginUser(Long id, Integer role) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        when(jwtUtil.getUserIdFromToken("valid")).thenReturn(id);
        lenient().when(jwtUtil.hasCurrentCredentials(eq("valid"), any(User.class))).thenReturn(true);
        when(userRepository.selectById(id)).thenReturn(user);
        return user;
    }

    private Product product() {
        Product product = new Product();
        product.setId(7L);
        product.setUserId(3L);
        product.setTitle("Cup");
        return product;
    }
}

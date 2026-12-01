package com.example.campussecondhand.controller;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.example.campussecondhand.entity.Message;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.repository.UserRepository;
import com.example.campussecondhand.service.MessageService;
import com.example.campussecondhand.util.JwtUtil;
import com.example.campussecondhand.service.CurrentUserService;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;



import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@ExtendWith(MockitoExtension.class)
class AccountPrivacyTest {
    @Mock private UserRepository userRepository;
    @Mock private JwtUtil jwtUtil;
    @Mock private MessageService messageService;
    @InjectMocks private UserController userController;
    @InjectMocks private MessageController messageController;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        CurrentUserService currentUser = new CurrentUserService(jwtUtil, userRepository);
        ReflectionTestUtils.setField(userController, "currentUserService", currentUser);
        ReflectionTestUtils.setField(messageController, "currentUserService", currentUser);
        mvc = MockMvcBuilders.standaloneSetup(userController, messageController).build();
    }

    private User account() {
        User user = new User();
        user.setId(1L);
        user.setUsername("student");
        user.setEmail("private@example.invalid");
        user.setPhone("private-phone");
        user.setPassword("private-password");
        return user;
    }

    private User login() {
        User user = account();
        when(jwtUtil.getUserIdFromToken("valid")).thenReturn(1L);
        lenient().when(jwtUtil.hasCurrentCredentials(eq("valid"), any(User.class))).thenReturn(true);
        when(userRepository.selectById(1L)).thenReturn(user);
        return user;
    }

    private Message message(Long receiverId) {
        Message message = new Message();
        message.setId(7L);
        message.setSenderId(2L);
        message.setReceiverId(receiverId);
        return message;
    }

    @Test
    void publicSellerProfileDoesNotExposeContactDetailsOrPassword() throws Exception {
        when(userRepository.selectById(1L)).thenReturn(account());
        mvc.perform(get("/api/user/user/1"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value("student"))
                .andExpect(jsonPath("$.data.email").doesNotExist())
                .andExpect(jsonPath("$.data.phone").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void ownProfileStillProvidesEmailAndPhone() throws Exception {
        login();
        mvc.perform(get("/api/user/profile").header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.data.email").value("private@example.invalid"))
                .andExpect(jsonPath("$.data.phone").value("private-phone"));
    }

    @Test
    void hiddenAccountHasNoPublicProfile() throws Exception {
        User user = account();
        user.setDeleted(1);
        when(userRepository.selectById(1L)).thenReturn(user);
        mvc.perform(get("/api/user/user/1")).andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void anonymousCannotSaveProfile() throws Exception {
        mvc.perform(put("/api/user/profile").contentType(MediaType.APPLICATION_JSON).content("{\"avatar\":\"/a.png\"}"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(userRepository);
    }

    @Test
    void disabledAccountCannotSaveProfile() throws Exception {
        login().setStatus(0);
        mvc.perform(put("/api/user/profile").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"avatar\":\"/a.png\"}"))
                .andExpect(jsonPath("$.code").value(401));
        verify(userRepository, never()).update(any(), any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void profileSaveOnlyWritesWhitelistedFields() throws Exception {
        User user = login();
        when(userRepository.update(isNull(), any())).thenReturn(1);
        mvc.perform(put("/api/user/profile").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\":\"/new.png\",\"id\":99,\"role\":1,\"status\":1,\"deleted\":0,\"password\":\"changed\"}"))
                .andExpect(jsonPath("$.code").value(200));
        ArgumentCaptor<UpdateWrapper> update = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(userRepository).update(isNull(), update.capture());
        String sqlSet = update.getValue().getSqlSet();
        assertTrue(sqlSet.contains("avatar="));
        for (String protectedColumn : new String[]{"role=", "status=", "deleted=", "password=", "id="}) {
            assertFalse(sqlSet.contains(protectedColumn));
        }
        assertEquals(0, user.getRole());
        assertEquals("private-password", user.getPassword());
        verify(userRepository, never()).updateById(any());
    }

    @Test
    void profileSaveCannotReactivateAnAccountDisabledDuringTheRequest() throws Exception {
        login();
        when(userRepository.update(isNull(), any())).thenReturn(0);
        mvc.perform(put("/api/user/profile").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"avatar\":\"/a.png\"}"))
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void duplicateUsernameHasClearError() throws Exception {
        login();
        when(userRepository.update(isNull(), any())).thenThrow(new DuplicateKeyException("duplicate username"));
        mvc.perform(put("/api/user/profile").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"other\"}"))
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void nullUsernameIsRejectedBeforeWriting() throws Exception {
        login();
        mvc.perform(put("/api/user/profile").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"username\":null}"))
                .andExpect(jsonPath("$.code").value(400));
        verify(userRepository, never()).update(any(), any());
    }

    @Test
    void strangerCannotMarkAnotherUsersMessageAsRead() throws Exception {
        login();
        when(messageService.findById(7L)).thenReturn(message(3L));
        mvc.perform(put("/api/messages/read/7").header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.code").value(403));
        verify(messageService, never()).markAsRead(anyLong(), anyLong());
    }

    @Test
    void recipientCanMarkMessageAsRead() throws Exception {
        login();
        when(messageService.findById(7L)).thenReturn(message(1L));
        when(messageService.markAsRead(7L, 1L)).thenReturn(true);
        mvc.perform(put("/api/messages/read/7").header("Authorization", "Bearer valid"))
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void anonymousMessageReadRequestReturnsLoginError() throws Exception {
        mvc.perform(put("/api/messages/read/7")).andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(messageService);
    }

    @Test
    void disabledUserCannotSendMessages() throws Exception {
        login().setStatus(0);
        mvc.perform(post("/api/messages/send").header("Authorization", "Bearer valid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"receiverId\":2,\"content\":\"Hi\"}"))
                .andExpect(jsonPath("$.code").value(401));
        verifyNoInteractions(messageService);
    }
}

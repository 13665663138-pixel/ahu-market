package com.example.campussecondhand.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.example.campussecondhand.repository.MessageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings({"rawtypes", "unchecked"})
class MessageReadScopeTest {
    @Mock private MessageRepository repository;
    @Mock private com.example.campussecondhand.repository.UserRepository users;
    @InjectMocks private MessageService service;

    @Test
    void outgoingContactDoesNotExposePrivateProfileFields() {
        var message=new com.example.campussecondhand.entity.Message();message.setSenderId(1L);message.setReceiverId(2L);
        var user=new com.example.campussecondhand.entity.User();user.setId(2L);user.setUsername("contact");
        user.setEmail("private@example.invalid");user.setPhone("private-phone");user.setPassword("private-hash");
        when(repository.findBySenderId(1L)).thenReturn(java.util.List.of(message));when(users.selectById(2L)).thenReturn(user);
        var contact=service.findBySenderId(1L).get(0).getReceiver();
        assertEquals("contact",contact.getUsername());assertNull(contact.getEmail());assertNull(contact.getPhone());assertNull(contact.getPassword());
        assertEquals("private@example.invalid",user.getEmail());
    }

    @Test
    void invalidOrSelfAddressedMessagesNeverInsert() {
        var message=new com.example.campussecondhand.entity.Message();message.setSenderId(1L);message.setReceiverId(1L);message.setContent("Hello");
        assertEquals(400,assertThrows(com.example.campussecondhand.exception.OrderOperationException.class,()->service.send(message)).getCode());
        message.setReceiverId(2L);message.setContent(" ");
        assertEquals(400,assertThrows(com.example.campussecondhand.exception.OrderOperationException.class,()->service.send(message)).getCode());
        message.setContent("a".repeat(2001));
        assertEquals(400,assertThrows(com.example.campussecondhand.exception.OrderOperationException.class,()->service.send(message)).getCode());
        verifyNoInteractions(repository,users);
    }

    @Test
    void disabledRecipientCannotReceiveNewMessages() {
        var sender=new com.example.campussecondhand.entity.User();sender.setId(1L);
        var receiver=new com.example.campussecondhand.entity.User();receiver.setId(2L);receiver.setStatus(0);
        var message=new com.example.campussecondhand.entity.Message();message.setSenderId(1L);message.setReceiverId(2L);message.setContent("Hello");
        when(users.selectById(1L)).thenReturn(sender);when(users.selectById(2L)).thenReturn(receiver);
        assertEquals(400,assertThrows(com.example.campussecondhand.exception.OrderOperationException.class,()->service.send(message)).getCode());
        verifyNoInteractions(repository);
    }

    @Test
    void singleMessageWriteIsRestrictedToItsRecipient() {
        when(repository.update(isNull(), any())).thenReturn(1);
        assertTrue(service.markAsRead(7L, 42L));
        ArgumentCaptor<UpdateWrapper> change = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(repository).update(isNull(), change.capture());
        UpdateWrapper wrapper = change.getValue();
        assertTrue(wrapper.getSqlSegment().contains("receiver_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(42L));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(7L));
        assertTrue(wrapper.getSqlSet().startsWith("is_read="));
        assertFalse(wrapper.getSqlSet().contains("content="));
        verify(repository, never()).updateById(any());
    }

    @Test
    void readAllWriteOnlyAffectsTheCurrentRecipientsUnreadMessages() {
        service.markAllAsRead(42L);
        ArgumentCaptor<UpdateWrapper> change = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(repository).update(isNull(), change.capture());
        UpdateWrapper wrapper = change.getValue();
        assertTrue(wrapper.getSqlSegment().contains("receiver_id"));
        assertTrue(wrapper.getSqlSegment().contains("is_read"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(42L));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(0));
        verify(repository, never()).updateById(any());
    }
}

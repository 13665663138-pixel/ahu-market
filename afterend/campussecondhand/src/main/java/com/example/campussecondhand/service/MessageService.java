package com.example.campussecondhand.service;

import com.example.campussecondhand.entity.Message;
import com.example.campussecondhand.entity.User;
import com.example.campussecondhand.exception.OrderOperationException;
import com.example.campussecondhand.repository.MessageRepository;
import com.example.campussecondhand.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class MessageService {

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private UserRepository userRepository;

    public List<Message> findByReceiverId(Long userId) {
        List<Message> messages = messageRepository.findByReceiverId(userId);
        messages.forEach(m -> {
            if (m.getSender() == null) {
                m.setSender(publicContact(userRepository.selectById(m.getSenderId())));
            }
        });
        return messages;
    }

    public List<Message> findBySenderId(Long userId) {
        List<Message> messages = messageRepository.findBySenderId(userId);
        messages.forEach(m -> {
            if (m.getReceiver() == null) {
                m.setReceiver(publicContact(userRepository.selectById(m.getReceiverId())));
            }
        });
        return messages;
    }

    public List<Message> findConversation(Long user1Id, Long user2Id) {
        return messageRepository.findConversation(user1Id, user2Id);
    }

    public Message findById(Long id) {
        return messageRepository.selectById(id);
    }

    public int countUnread(Long userId) {
        return messageRepository.countUnread(userId);
    }

    public Message send(Message message) {
        if(message==null || message.getSenderId()==null || message.getReceiverId()==null
                || message.getSenderId().equals(message.getReceiverId()))
            throw new OrderOperationException(400,"请选择有效的收件人");
        if(message.getContent()==null || message.getContent().trim().isEmpty() || message.getContent().trim().length()>2000)
            throw new OrderOperationException(400,"消息内容需要1至2000个字符");
        if(!OrderService.isActive(userRepository.selectById(message.getSenderId())))
            throw new OrderOperationException(401,"请重新登录");
        if(!OrderService.isActive(userRepository.selectById(message.getReceiverId())))
            throw new OrderOperationException(400,"收件人当前不可联系");
        message.setContent(message.getContent().trim());
        message.setCreatedTime(LocalDateTime.now());
        message.setIsRead(0);
        if(messageRepository.insert(message)!=1) throw new OrderOperationException(409,"消息未发送成功，请重试");
        return message;
    }

    private User publicContact(User user) {
        return com.example.campussecondhand.util.PublicUsers.contact(user);
    }

    public boolean markAsRead(Long id, Long receiverId) {
        return messageRepository.update(null, new UpdateWrapper<Message>()
                .eq("id", id).eq("receiver_id", receiverId).set("is_read", 1)) == 1;
    }

    public boolean markAllAsRead(Long userId) {
        messageRepository.update(null, new UpdateWrapper<Message>()
                .eq("receiver_id", userId).eq("is_read", 0).set("is_read", 1));
        return true;
    }

    public int delete(Long id) {
        return messageRepository.deleteById(id);
    }
}

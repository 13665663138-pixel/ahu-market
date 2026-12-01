package com.example.campussecondhand.util;
import com.example.campussecondhand.entity.User;

public final class PublicUsers {
    private PublicUsers() {}
    public static User contact(User user) {
        if(user==null)return null;
        User contact=new User();contact.setId(user.getId());contact.setUsername(user.getUsername());contact.setAvatar(user.getAvatar());
        contact.setRole(null);contact.setStatus(null);contact.setDeleted(null);
        return contact;
    }
}

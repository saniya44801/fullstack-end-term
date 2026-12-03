package com.ps12.fractional.auth.dto;

import com.ps12.fractional.user.Role;
import com.ps12.fractional.user.User;

public record UserResponse(Long id, String email, String name, Role role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getName(), user.getRole());
    }
}

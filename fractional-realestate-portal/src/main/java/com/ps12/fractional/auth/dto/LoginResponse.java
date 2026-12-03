package com.ps12.fractional.auth.dto;

import com.ps12.fractional.user.Role;

public record LoginResponse(String token, Role role, Long userId, String name) {
}

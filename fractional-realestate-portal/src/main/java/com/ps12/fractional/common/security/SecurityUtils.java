package com.ps12.fractional.common.security;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.user.Role;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Long currentUserId() {
        return payload().userId();
    }

    public static String currentEmail() {
        return payload().email();
    }

    public static Role currentRole() {
        return payload().role();
    }

    public static boolean isAdmin() {
        return currentRole() == Role.ADMIN;
    }

    public static boolean isBroker() {
        return currentRole() == Role.BROKER;
    }

    public static boolean isInvestor() {
        return currentRole() == Role.INVESTOR;
    }

    private static JwtService.TokenPayload payload() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof JwtService.TokenPayload payload)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return payload;
    }
}

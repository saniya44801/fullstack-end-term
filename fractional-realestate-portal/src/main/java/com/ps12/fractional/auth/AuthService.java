package com.ps12.fractional.auth;

import com.ps12.fractional.auth.dto.LoginRequest;
import com.ps12.fractional.auth.dto.LoginResponse;
import com.ps12.fractional.auth.dto.RegisterRequest;
import com.ps12.fractional.auth.dto.UserResponse;
import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.common.security.JwtService;
import com.ps12.fractional.common.security.SecurityUtils;
import com.ps12.fractional.user.Role;
import com.ps12.fractional.user.User;
import com.ps12.fractional.user.UserRepository;
import com.ps12.fractional.wallet.Wallet;
import com.ps12.fractional.wallet.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (request.role() == Role.ADMIN) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, "Role must be INVESTOR or BROKER");
        }
        String email = normalize(request.email());
        if (userRepository.existsByEmail(email)) {
            throw duplicateEmail();
        }
        User user;
        try {
            user = userRepository.saveAndFlush(User.builder()
                    .email(email)
                    .passwordHash(passwordEncoder.encode(request.password()))
                    .name(request.name().trim())
                    .role(request.role())
                    .build());
        } catch (DataIntegrityViolationException ex) {
            throw duplicateEmail();
        }
        if (user.getRole() == Role.INVESTOR) {
            walletRepository.save(Wallet.builder()
                    .userId(user.getId())
                    .balance(BigDecimal.ZERO)
                    .build());
        }
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalize(request.email()))
                .orElseThrow(AuthService::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        String token = jwtService.generate(user.getId(), user.getEmail(), user.getRole());
        return new LoginResponse(token, user.getRole(), user.getId(), user.getName());
    }

    @Transactional(readOnly = true)
    public UserResponse me() {
        return userRepository.findById(SecurityUtils.currentUserId())
                .map(UserResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, HttpStatus.UNAUTHORIZED, "Authentication required"));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.UNAUTHORIZED, HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }

    private static BusinessException duplicateEmail() {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST, "Email is already registered");
    }
}

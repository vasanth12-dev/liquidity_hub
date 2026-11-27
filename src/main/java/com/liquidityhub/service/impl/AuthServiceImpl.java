package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AppConstants;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.LoginRequest;
import com.liquidityhub.dto.request.RegisterRequest;
import com.liquidityhub.dto.response.LoginResponse;
import com.liquidityhub.dto.response.UserResponse;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.UserStatus;
import com.liquidityhub.exception.DuplicateResourceException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.UserMapper;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.security.CustomUserDetails;
import com.liquidityhub.security.JwtTokenProvider;
import com.liquidityhub.service.AuthService;
import com.liquidityhub.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authenticates users and registers new accounts.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final CorporateEntityRepository corporateEntityRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final AuditService auditService;

    @Override
    public LoginResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));

        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String token = jwtTokenProvider.generateToken(userDetails);

        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", userDetails.getUsername()));

        log.info("User authenticated successfully: {}", userDetails.getUsername());
        auditService.log(userDetails.getUserId(), userDetails.getUsername(),
                AuditAction.USER_LOGIN, "USER", userDetails.getUserId(),
                null, null, SecurityUtil.getClientIp(), AppConstants.OUTCOME_SUCCESS);

        return LoginResponse.builder()
                .token(token)
                .userId(userDetails.getUserId())
                .name(user.getName())
                .role(userDetails.getRole())
                .expiresAt(jwtTokenProvider.extractExpiration(token))
                .build();
    }

    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            log.warn("Registration rejected: email already in use {}", request.getEmail());
            throw new DuplicateResourceException("User", "email", request.getEmail());
        }

        CorporateEntity entity = resolveEntity(request.getEntityId());

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .phone(request.getPhone())
                .entity(entity)
                .status(UserStatus.ACTIVE)
                .build();

        User saved = userRepository.save(user);
        log.info("New user registered: {} (role={})", saved.getEmail(), saved.getRole());

        auditService.log(saved.getUserId(), saved.getEmail(),
                AuditAction.USER_CREATED, "USER", saved.getUserId(),
                null, null, SecurityUtil.getClientIp(), AppConstants.OUTCOME_SUCCESS);

        return userMapper.toResponse(saved);
    }

    private CorporateEntity resolveEntity(Long entityId) {
        if (entityId == null) {
            return null;
        }
        return corporateEntityRepository.findById(entityId)
                .orElseThrow(() -> new ResourceNotFoundException("CorporateEntity", "id", entityId));
    }
}

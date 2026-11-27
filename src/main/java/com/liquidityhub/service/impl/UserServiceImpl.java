package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.UpdateUserRequest;
import com.liquidityhub.dto.response.UserResponse;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.UserStatus;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.UserMapper;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.service.UserService;
import com.liquidityhub.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User administration: listing, retrieval, profile updates and lifecycle
 * status transitions (activate / deactivate / lock).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final CorporateEntityRepository corporateEntityRepository;
    private final UserMapper userMapper;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public Page<UserResponse> getAllUsers(Pageable pageable) {
        return userRepository.findAll(pageable).map(userMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long userId) {
        return userMapper.toResponse(findUserOrThrow(userId));
    }

    @Override
    @Transactional
    public UserResponse updateUser(Long userId, UpdateUserRequest request) {
        User user = findUserOrThrow(userId);
        user.setName(request.getName());
        user.setRole(request.getRole());
        user.setPhone(request.getPhone());
        user.setEntity(resolveEntity(request.getEntityId()));

        User saved = userRepository.save(user);
        log.info("User {} updated by {}", userId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.USER_UPDATED, saved.getUserId());
        return userMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void activateUser(Long userId) {
        changeStatus(userId, UserStatus.ACTIVE, AuditAction.USER_ACTIVATED);
    }

    @Override
    @Transactional
    public void deactivateUser(Long userId) {
        changeStatus(userId, UserStatus.INACTIVE, AuditAction.USER_DEACTIVATED);
    }

    @Override
    @Transactional
    public void lockUser(Long userId) {
        changeStatus(userId, UserStatus.LOCKED, AuditAction.USER_LOCKED);
    }

    private void changeStatus(Long userId, UserStatus status, String action) {
        User user = findUserOrThrow(userId);
        user.setStatus(status);
        userRepository.save(user);
        log.info("User {} status changed to {} by {}", userId, status, SecurityUtil.getCurrentUserEmail());
        recordAudit(action, userId);
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
    }

    private CorporateEntity resolveEntity(Long entityId) {
        if (entityId == null) {
            return null;
        }
        return corporateEntityRepository.findById(entityId)
                .orElseThrow(() -> new ResourceNotFoundException("CorporateEntity", "id", entityId));
    }

    private void recordAudit(String action, Long recordId) {
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                action, "USER", recordId, SecurityUtil.getClientIp());
    }
}

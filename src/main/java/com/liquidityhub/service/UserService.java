package com.liquidityhub.service;

import com.liquidityhub.dto.request.UpdateUserRequest;
import com.liquidityhub.dto.response.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * User administration operations.
 */
public interface UserService {

    Page<UserResponse> getAllUsers(Pageable pageable);

    UserResponse getUserById(Long userId);

    UserResponse updateUser(Long userId, UpdateUserRequest request);

    void activateUser(Long userId);

    void deactivateUser(Long userId);

    void lockUser(Long userId);
}

package com.liquidityhub.service;

import com.liquidityhub.dto.request.LoginRequest;
import com.liquidityhub.dto.request.RegisterRequest;
import com.liquidityhub.dto.response.LoginResponse;
import com.liquidityhub.dto.response.UserResponse;

/**
 * Authentication and self-registration operations.
 */
public interface AuthService {

    LoginResponse login(LoginRequest request);

    UserResponse register(RegisterRequest request);
}

package com.liquidityhub.security;

import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.UserStatus;
import com.liquidityhub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads users for authentication by email. Inactive and locked accounts are
 * rejected so they cannot obtain a session.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> {
                    log.warn("Authentication lookup failed: no user with email {}", email);
                    return new UsernameNotFoundException("User not found with email: " + email);
                });

        if (user.getStatus() != UserStatus.ACTIVE) {
            log.warn("Authentication blocked: user {} has status {}", email, user.getStatus());
            throw new UsernameNotFoundException("User account is not active: " + email);
        }

        return new CustomUserDetails(user);
    }
}

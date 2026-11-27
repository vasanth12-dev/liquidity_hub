package com.liquidityhub.config;

import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.EntityStatus;
import com.liquidityhub.entity.enums.UserRole;
import com.liquidityhub.entity.enums.UserStatus;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent bootstrap of a default corporate entity and a TREASURY_ADMIN user
 * so the platform is usable on first start. Runs only when the user table is
 * empty, avoiding duplicate-key issues on restart.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private static final String DEFAULT_ADMIN_EMAIL = "admin@liquidityhub.com";
    private static final String DEFAULT_ADMIN_PASSWORD = "Admin@123";

    private final UserRepository userRepository;
    private final CorporateEntityRepository corporateEntityRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            log.info("DataInitializer: users already present, skipping seed");
            return;
        }

        CorporateEntity rootEntity = corporateEntityRepository.save(CorporateEntity.builder()
                .entityName("LiquidityHub Group Holdings")
                .registrationNumber("REG-0001")
                .country("GB")
                .currency("GBP")
                .treasuryRegionId("EMEA")
                .status(EntityStatus.ACTIVE)
                .build());

        User admin = User.builder()
                .name("Platform Administrator")
                .email(DEFAULT_ADMIN_EMAIL)
                .password(passwordEncoder.encode(DEFAULT_ADMIN_PASSWORD))
                .role(UserRole.TREASURY_ADMIN)
                .phone("+44-000-000000")
                .entity(rootEntity)
                .status(UserStatus.ACTIVE)
                .build();
        userRepository.save(admin);

        log.info("DataInitializer: seeded root entity '{}' and default admin '{}'",
                rootEntity.getEntityName(), DEFAULT_ADMIN_EMAIL);
    }
}

package com.gettogether.users.internal;

import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the configured admin at startup. This is the only way an admin comes to exist: registration always
 * creates a normal user.
 */
@Component
@EnableConfigurationProperties(AdminProperties.class)
class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final AdminProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;

    AdminSeeder(AdminProperties properties, UserRepository userRepository, PasswordEncoder passwordEncoder,
            Validator validator) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.isConfigured()) {
            log.warn("No admin account configured. Set ADMIN_EMAIL and ADMIN_PASSWORD to create one.");
            return;
        }
        RegisterRequest account = validated();
        userRepository.findByEmailIgnoreCase(account.email()).ifPresentOrElse(
                user -> refresh(user, account.password()),
                () -> {
                    userRepository.save(User.admin(account.name(), account.email(),
                            passwordEncoder.encode(account.password())));
                    log.info("Admin account created");
                });
    }

    /** The admin follows the same rules for name, email and password as any other account. */
    private RegisterRequest validated() {
        RegisterRequest account = new RegisterRequest(properties.name(), properties.email(), properties.password());
        var violations = validator.validate(account);
        if (!violations.isEmpty()) {
            var first = violations.iterator().next();
            throw new IllegalStateException(
                    "Invalid admin account setting '" + first.getPropertyPath() + "': " + first.getMessage());
        }
        return account;
    }

    private void refresh(User user, String password) {
        if (user.getRole() != Role.ADMIN) {
            // Anyone could have registered this address, so it is never promoted: that would hand them the role.
            log.error("ADMIN_EMAIL belongs to a normal account, so no admin was created. Use another address.");
        } else if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            user.changePasswordHash(passwordEncoder.encode(password));
            log.info("Admin password updated");
        }
    }
}

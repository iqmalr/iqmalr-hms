package org.iqmalr.hms.seeder;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.constant.Constant;
import org.iqmalr.hms.entity.UserAccount;
import org.iqmalr.hms.repository.UserAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.Set;

// First user: there is no public register endpoint, so an empty user table needs env credentials.
@Order(1)
@Component
@RequiredArgsConstructor
public class AdminSeeder implements ApplicationRunner {
    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    @Value("${iqmalrhms.admin.username:}")
    private String username;
    @Value("${iqmalrhms.admin.password:}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        if (userAccountRepository.count() > 0) {
            return;
        }
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new IllegalStateException(Constant.ADMIN_MISSING);
        }
        userAccountRepository.save(UserAccount.builder()
                .username(username)
                .password(passwordEncoder.encode(password))
                .roles(new HashSet<>(Set.of(Role.ADMIN)))
                .build());
    }
}

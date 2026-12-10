package ru.fa.schedule.config;

import org.slf4j.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.UserRepository;
import ru.fa.schedule.service.SchoolService;
import java.util.Locale;

@Configuration
public class SecurityConfiguration {
    private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean public CommandLineRunner bootstrapAdmin(SchoolService schools,
        @Value("${BOOTSTRAP_ADMIN_USERNAME:}") String username, @Value("${BOOTSTRAP_ADMIN_PASSWORD:}") String password) {
        return args -> { if (!username.isBlank()) schools.bootstrap(username, password); };
    }
    @Bean UserDetailsService userDetailsService(UserRepository users) {
        return username -> {
            AppUser user = users.findByUsername(username.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new UsernameNotFoundException("Неверный логин или пароль"));
            return User.withUsername(user.username).password(user.passwordHash).roles(user.role.name()).build();
        };
    }
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, UserRepository users) throws Exception {
        var success = new SavedRequestAwareAuthenticationSuccessHandler();
        success.setDefaultTargetUrl("/schedule");
        success.setAlwaysUseDefaultTargetUrl(true);
        return http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/register", "/css/**", "/js/**", "/error").permitAll()
                .requestMatchers("/approval", "/error/forbidden").authenticated()
                .requestMatchers("/system/**").access((authentication, context) -> new AuthorizationDecision(
                    users.findByUsername(authentication.get().getName()).map(u -> u.role == Role.SUPER_ADMIN && u.approvalStatus == ApprovalStatus.APPROVED).orElse(false)))
                // Берём роль и статус из БД: отзыв доступа действует и для уже открытой сессии.
                .requestMatchers("/admin/**").access((authentication, context) -> new AuthorizationDecision(
                    users.findByUsername(authentication.get().getName()).map(u -> u.role == Role.ADMIN && u.school != null && u.approvalStatus == ApprovalStatus.APPROVED).orElse(false)))
                .anyRequest().access((authentication, context) -> new AuthorizationDecision(
                    users.findByUsername(authentication.get().getName()).map(u -> u.role != Role.SUPER_ADMIN && u.school != null && u.approvalStatus == ApprovalStatus.APPROVED).orElse(false))))
            .addFilterAfter(new MembershipGateFilter(users), AnonymousAuthenticationFilter.class)
            .formLogin(form -> form.loginPage("/login")
                .successHandler((request, response, authentication) -> {
                    log.info("auth.login_success user={}", authentication.getName());
                    AppUser user = users.findByUsername(authentication.getName()).orElseThrow();
                    if (user.approvalStatus != ApprovalStatus.APPROVED) response.sendRedirect(request.getContextPath() + "/approval");
                    else if (user.role == Role.SUPER_ADMIN) response.sendRedirect(request.getContextPath() + "/system/schools");
                    else success.onAuthenticationSuccess(request, response, authentication);
                })
                .failureHandler((request, response, exception) -> {
                    log.warn("auth.login_failed");
                    response.sendRedirect("/login?error");
                }).permitAll())
            .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
            .exceptionHandling(errors -> errors.accessDeniedPage("/error/forbidden"))
            .build();
    }
}

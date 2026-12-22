package cn.studyroom;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import tools.jackson.databind.ObjectMapper;

@Configuration
class SecurityConfig {
    @Bean
    SecurityFilterChain security(HttpSecurity http, Accounts accounts, ObjectMapper json) {
        http
            .csrf(csrf -> csrf.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
            .requestCache(cache -> cache.disable())
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/api/auth/csrf", "/api/auth/login").permitAll()
                .requestMatchers("/api/auth/**").authenticated()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/rooms", "/api/rooms/**", "/api/open-slots/**",
                                 "/api/reservations", "/api/reservations/**").hasRole("STUDENT")
                .anyRequest().denyAll())
            .formLogin(login -> login
                .loginProcessingUrl("/api/auth/login")
                .successHandler((request, response, auth) -> {
                    Account account = accounts.findByUsername(auth.getName()).orElseThrow();
                    writeJson(response, 200, AuthController.Identity.of(account), json);
                })
                .failureHandler((request, response, error) -> writeJson(response, 401,
                    new ApiErrors.Body("LOGIN_FAILED", "账号或密码错误"), json)))
            .logout(logout -> logout
                .logoutRequestMatcher(request -> request.getMethod().equals("POST")
                    && request.getServletPath().equals("/api/auth/logout")
                    && SecurityContextHolder.getContext().getAuthentication() != null)
                .logoutSuccessHandler((request, response, auth) -> response.setStatus(204)))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, error) -> writeJson(response, 401,
                    new ApiErrors.Body("UNAUTHENTICATED", "请先登录"), json))
                .accessDeniedHandler((request, response, error) -> {
                    boolean csrf = error instanceof org.springframework.security.web.csrf.CsrfException;
                    boolean signedIn = SecurityContextHolder.getContext().getAuthentication() != null;
                    if (csrf && !signedIn && !request.getServletPath().equals("/api/auth/login")) {
                        writeJson(response, 401, new ApiErrors.Body("UNAUTHENTICATED", "请先登录"), json);
                        return;
                    }
                    var body = csrf ? new ApiErrors.Body("CSRF_INVALID", "请求校验已失效，请重试")
                                    : new ApiErrors.Body("FORBIDDEN", "当前账号无权访问");
                    writeJson(response, 403, body, json);
                }));
        return http.build();
    }

    @Bean
    UserDetailsService users(Accounts accounts) {
        return username -> accounts.findByUsername(username)
            .map(account -> User.withUsername(account.username).password(account.passwordHash)
                .roles(account.role.name()).disabled(!account.enabled).build())
            .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void writeJson(HttpServletResponse response, int status, Object body, ObjectMapper json)
        throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getOutputStream(), body);
    }
}

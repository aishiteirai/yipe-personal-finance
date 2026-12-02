package com.yipe.finance.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Segurança de tudo que não é /api/** (essa parte fica em ApiSecurityConfig, com token Bearer).
 *
 * <ul>
 *   <li>Frontend (/app) e redirecionamentos dos endereços antigos: públicos (os dados vêm da API, que exige token).</li>
 *   <li>Documentação da API (/swagger-ui.html, /v3/api-docs): usuário e senha do YIPE por HTTP Basic.</li>
 *   <li>Console do H2 (só existe no perfil dev): mesmo HTTP Basic.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Value("${yipe.auth.username:admin}")
    private String username;

    @Value("${yipe.auth.password:admin}")
    private String password;

    @Bean
    @Order(2)
    public SecurityFilterChain webFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/h2-console/**").authenticated()
                .anyRequest().permitAll())
            .httpBasic(basic -> basic.realmName("YIPE"))
            .formLogin(form -> form.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // Sem formulários nem cookies de sessão: não há o que proteger com CSRF fora da API.
            .csrf(csrf -> csrf.disable())
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));   // console do H2 usa frames
        return http.build();
    }

    @Bean
    public UserDetailsService userDetailsService(PasswordEncoder encoder) {
        if ("admin".equals(username) && "admin".equals(password)) {
            log.warn("Usando credenciais padrão admin/admin. Defina YIPE_USER e YIPE_PASSWORD "
                    + "antes de acessar o YIPE pelo celular ou pela rede.");
        }
        return new InMemoryUserDetailsManager(
            User.withUsername(username)
                .password(encoder.encode(password))
                .roles("USER")
                .build()
        );
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

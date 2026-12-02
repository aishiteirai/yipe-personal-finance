package com.yipe.finance.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Autentica requisições da API pelo cabeçalho {@code Authorization: Bearer <token>}.
 * Não é um @Component de propósito: só entra na cadeia de segurança de /api/** (ver ApiSecurityConfig).
 */
public class BearerTokenFilter extends OncePerRequestFilter {

    /** Atributo da requisição com o token cru, usado pelo logout para revogar o próprio token. */
    public static final String TOKEN_ATTRIBUTE = BearerTokenFilter.class.getName() + ".token";

    private final ApiTokenService tokenService;

    public BearerTokenFilter(ApiTokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = header.substring(7).trim();
            tokenService.authenticate(token).ifPresent(t -> {
                var auth = new UsernamePasswordAuthenticationToken(t.getUsuario(), null,
                        List.of(new SimpleGrantedAuthority("ROLE_USER")));
                SecurityContextHolder.getContext().setAuthentication(auth);
                request.setAttribute(TOKEN_ATTRIBUTE, token);
            });
        }
        chain.doFilter(request, response);
    }
}

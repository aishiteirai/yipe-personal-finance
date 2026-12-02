package com.yipe.finance.api;

import com.yipe.finance.api.dto.AuthDtos.LoginRequest;
import com.yipe.finance.api.dto.AuthDtos.LoginResponse;
import com.yipe.finance.api.dto.AuthDtos.Me;
import com.yipe.finance.security.ApiTokenService;
import com.yipe.finance.security.BearerTokenFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação")
public class AuthApiController {

    private final UserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final ApiTokenService tokenService;

    public AuthApiController(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder,
                             ApiTokenService tokenService) {
        this.userDetailsService = userDetailsService;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    @Operation(summary = "Troca usuário e senha por um token de acesso (envie em Authorization: Bearer)")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        UserDetails user;
        try {
            user = userDetailsService.loadUserByUsername(request.username());
        } catch (UsernameNotFoundException e) {
            throw new BadCredentialsException("Usuário ou senha inválidos.");
        }
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BadCredentialsException("Usuário ou senha inválidos.");
        }
        ApiTokenService.IssuedToken issued = tokenService.issue(user.getUsername(), request.device());
        return new LoginResponse(issued.token(), user.getUsername());
    }

    @Operation(summary = "Revoga o token usado nesta requisição")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        Object token = request.getAttribute(BearerTokenFilter.TOKEN_ATTRIBUTE);
        if (token instanceof String t) tokenService.revoke(t);
    }

    @Operation(summary = "Usuário autenticado")
    @GetMapping("/me")
    public Me me(Authentication authentication) {
        return new Me(authentication.getName());
    }
}

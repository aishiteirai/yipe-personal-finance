package com.yipe.finance.security;

import com.yipe.finance.entity.ApiToken;
import com.yipe.finance.repository.ApiTokenRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Emite e valida tokens opacos da API.
 *
 * <p>O token tem 256 bits aleatórios e só é mostrado uma vez (na resposta do login). No banco fica o
 * SHA-256 dele, então um vazamento do banco não dá acesso. Cada token guarda um BCrypt de "usuario:senha":
 * se YIPE_USER ou YIPE_PASSWORD mudarem, os tokens antigos são apagados na inicialização.
 */
@Service
public class ApiTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    /** Gravar "último uso" no máximo a cada 5 min, para não escrever no banco a cada requisição. */
    private static final Duration TOUCH_INTERVAL = Duration.ofMinutes(5);

    private final ApiTokenRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final String credentials;

    public ApiTokenService(ApiTokenRepository repository, PasswordEncoder passwordEncoder,
                           @Value("${yipe.auth.username:admin}") String username,
                           @Value("${yipe.auth.password:admin}") String password) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        // SHA-256 antes do BCrypt: o BCrypt rejeita entradas acima de 72 bytes (senhas longas).
        this.credentials = hash(username + ":" + password);
    }

    public record IssuedToken(String token, Long id) {}

    @Transactional
    public IssuedToken issue(String usuario, String dispositivo) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String device = dispositivo == null || dispositivo.isBlank() ? null
                : dispositivo.substring(0, Math.min(100, dispositivo.length()));
        ApiToken saved = repository.save(new ApiToken(hash(token), usuario, passwordEncoder.encode(credentials),
                device, Instant.now()));
        return new IssuedToken(token, saved.getId());
    }

    @Transactional
    public Optional<ApiToken> authenticate(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        Optional<ApiToken> found = repository.findByTokenHash(hash(token));
        found.ifPresent(t -> {
            Instant now = Instant.now();
            if (t.getUltimoUso().plus(TOUCH_INTERVAL).isBefore(now)) t.setUltimoUso(now);
        });
        return found;
    }

    @Transactional
    public void revoke(String token) {
        repository.findByTokenHash(hash(token)).ifPresent(repository::delete);
    }

    /** Apaga tokens emitidos com outro usuário/senha. Retorna quantos foram revogados. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public int revokeTokensFromOldCredentials() {
        List<ApiToken> stale = repository.findAll().stream()
                .filter(t -> !passwordEncoder.matches(credentials, t.getCredencial()))
                .toList();
        repository.deleteAll(stale);
        return stale.size();
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

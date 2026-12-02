package com.yipe.finance.api;

import com.yipe.finance.service.StatementImportService;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Guarda as prévias de importação entre a revisão e a confirmação. A API não tem sessão, então a prévia
 * fica em memória por 30 minutos, identificada por um UUID. (Reiniciar o servidor descarta as prévias.)
 */
@Component
public class ImportPreviewStore {

    static final Duration TTL = Duration.ofMinutes(30);

    private record Entry(StatementImportService.Preview preview, Instant createdAt) {}

    private final Map<String, Entry> previews = new ConcurrentHashMap<>();

    public String put(StatementImportService.Preview preview) {
        purgeExpired();
        String id = UUID.randomUUID().toString();
        previews.put(id, new Entry(preview, Instant.now()));
        return id;
    }

    public Optional<StatementImportService.Preview> get(String id) {
        Entry e = previews.get(id);
        if (e == null || e.createdAt().plus(TTL).isBefore(Instant.now())) return Optional.empty();
        return Optional.of(e.preview());
    }

    /** Remove e devolve: cada prévia só pode ser confirmada uma vez. */
    public Optional<StatementImportService.Preview> take(String id) {
        Optional<StatementImportService.Preview> p = get(id);
        previews.remove(id);
        return p;
    }

    private void purgeExpired() {
        Instant limit = Instant.now().minus(TTL);
        previews.values().removeIf(e -> e.createdAt().isBefore(limit));
    }
}

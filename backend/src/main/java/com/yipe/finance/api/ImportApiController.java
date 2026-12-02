package com.yipe.finance.api;

import com.yipe.finance.api.dto.ImportDtos.*;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.exception.ResourceNotFoundException;
import com.yipe.finance.service.ImportExportService;
import com.yipe.finance.service.StatementImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Importação e backup")
public class ImportApiController {

    private final StatementImportService statementImport;
    private final ImportPreviewStore store;
    private final ImportExportService backup;

    public ImportApiController(StatementImportService statementImport, ImportPreviewStore store,
                               ImportExportService backup) {
        this.statementImport = statementImport;
        this.store = store;
        this.backup = backup;
    }

    @Operation(summary = "Lê um extrato (OFX/CSV) e devolve a prévia para revisão. Nada é salvo ainda.")
    @PostMapping(value = "/imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImportPreview preview(@RequestParam("file") MultipartFile file, @RequestParam("account") String account)
            throws IOException {
        StatementImportService.Preview preview =
                statementImport.prepare(file.getBytes(), file.getOriginalFilename(), account);
        return ImportPreview.of(store.put(preview), preview);
    }

    @GetMapping("/imports/{id}")
    public ImportPreview getPreview(@PathVariable String id) {
        return store.get(id).map(p -> ImportPreview.of(id, p))
                .orElseThrow(() -> new ResourceNotFoundException("Prévia de importação", id));
    }

    @Operation(summary = "Grava as linhas escolhidas da prévia (cada prévia só pode ser confirmada uma vez)")
    @PostMapping("/imports/{id}/confirm")
    public ImportResult confirm(@PathVariable String id, @RequestBody ImportConfirm body) {
        StatementImportService.Preview preview = store.take(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prévia de importação", id));
        Set<Integer> include = body.include() == null ? Set.of() : body.include();
        Map<Integer, TransactionType> types = new HashMap<>();
        if (body.types() != null) {
            body.types().forEach((i, t) -> types.put(i, "IGNORE".equals(t) ? null : TransactionType.valueOf(t)));
        }
        Map<Integer, String> categories = body.categories() == null ? Map.of() : body.categories();
        StatementImportService.Result r = statementImport.confirm(preview, include, types, categories);
        return new ImportResult(r.importadas(), r.ignoradas());
    }

    @Operation(summary = "Restaura um backup CSV do YIPE (gerado por GET /export). Lançamentos já existentes "
            + "são ignorados, então restaurar o mesmo arquivo duas vezes não duplica.")
    @PostMapping(value = "/backup/restore", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BackupRestoreResult restore(@RequestParam("file") MultipartFile file) throws Exception {
        List<String[]> rows;
        try (var reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            rows = backup.parseRows(reader);
        }
        if (rows.isEmpty()) {
            throw new com.yipe.finance.importer.StatementFormatException(
                    "Nenhuma linha válida. O arquivo precisa ser um backup CSV gerado pelo YIPE.");
        }
        ImportExportService.ImportResult r = backup.confirmImport(rows);
        return new BackupRestoreResult(r.imported(), r.skipped(), r.errors());
    }

    @Operation(summary = "Backup de todos os lançamentos em CSV (formato próprio do YIPE)")
    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> export() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"yipe_backup_" + LocalDate.now() + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(backup.exportCsv().getBytes(StandardCharsets.UTF_8));
    }
}

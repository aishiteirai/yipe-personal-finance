package com.yipe.finance.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.service.StatementImportService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ImportDtos {
    private ImportDtos() {}

    /**
     * @param type       tipo sugerido; null = "não importar" (ex.: pagamento recebido no cartão)
     * @param amount     sempre positivo, exceto estorno no cartão (negativo: abate da fatura)
     */
    public record ImportRow(int index, LocalDate date, String description, @Money BigDecimal amount,
                            @Schema(nullable = true) TransactionType type, @Schema(nullable = true) String category, String installment,
                            @Schema(nullable = true) String externalId, boolean duplicate, @Schema(nullable = true) String note,
                            boolean includedByDefault) {
        static ImportRow of(StatementImportService.Candidate c) {
            return new ImportRow(c.index(), c.data(), c.descricao(), c.valor(), c.tipo(), c.categoria(),
                    c.parcela(), c.idExterno(), c.duplicada(), c.observacao(), c.incluidaPorPadrao());
        }
    }

    /** @param id identificador da prévia, usado na confirmação (vale por 30 minutos) */
    public record ImportPreview(String id, String account, boolean card, String format, int skippedLines,
                                long selected, long duplicates, List<ImportRow> rows) {
        public static ImportPreview of(String id, StatementImportService.Preview p) {
            return new ImportPreview(id, p.conta(), p.cartao(), p.formato(), p.linhasIgnoradas(),
                    p.totalIncluidas(), p.totalDuplicadas(),
                    p.candidatos().stream().map(ImportRow::of).toList());
        }
    }

    /**
     * Decisões do usuário na revisão.
     *
     * @param include    índices das linhas a importar
     * @param types      tipo escolhido por índice; valor "IGNORE" = não importar. Ausente = o sugerido
     * @param categories categoria escolhida por índice; "" = sem categoria. Ausente = a sugerida
     */
    public record ImportConfirm(Set<Integer> include, Map<Integer, String> types, Map<Integer, String> categories) {}

    public record ImportResult(int imported, int ignored) {}

    /** @param skipped já existiam (ignorados) · @param errors linhas que não puderam ser lidas */
    public record BackupRestoreResult(int imported, int skipped, int errors) {}
}

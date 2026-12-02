package com.yipe.finance.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.yipe.finance.entity.Transaction;
import com.yipe.finance.entity.TransactionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class TransactionDtos {
    private TransactionDtos() {}

    public record TransactionView(Long id, LocalDate date, TransactionType type, String typeLabel,
                                  @Money BigDecimal amount, @Schema(nullable = true) String category, String account,
                                  String description, String installment, boolean imported) {
        public static TransactionView of(Transaction t) {
            return new TransactionView(t.getId(), t.getData(), t.getTipo(), t.getTipo().getDisplayName(),
                    t.getValor(), t.getCategoria(), t.getConta(), t.getDescricao(), t.getParcela(),
                    t.getIdExterno() != null);
        }
    }

    /**
     * Repetição ao criar um lançamento.
     *
     * @param kind   {@code INSTALLMENTS}: divide o valor em N parcelas ("1/N"...);
     *               {@code MONTHLY}: repete o mesmo valor por N meses
     * @param months quantidade de meses/parcelas (2 a 120)
     */
    public record Recurrence(@NotNull RecurrenceKind kind, @NotNull @Min(2) @Max(120) Integer months) {}

    public enum RecurrenceKind { INSTALLMENTS, MONTHLY }

    public record CreateTransaction(@NotNull TransactionType type, @NotNull LocalDate date,
                                    @NotNull @Positive @Money BigDecimal amount, String category,
                                    @NotBlank String account, @NotBlank @Size(max = 255) String description,
                                    @Valid Recurrence recurrence) {}

    public record UpdateTransaction(@NotNull TransactionType type, @NotNull LocalDate date,
                                    @NotNull @Money BigDecimal amount, String category,
                                    @NotBlank String account, @NotBlank @Size(max = 255) String description) {}

    /** Alteração em massa: campos nulos/vazios não mudam. */
    public record BulkUpdate(@NotEmpty List<Long> ids, String account, String category) {}

    public record BulkResult(int updated) {}

    /**
     * Nova configuração de uma compra parcelada.
     *
     * @param day     dia do mês de cada parcela (1–31; em meses curtos usa o último dia)
     * @param count   quantidade de parcelas
     * @param amount  valor de cada parcela
     * @param account conta ou cartão
     */
    public record RestructureInstallments(@NotNull @Min(1) @Max(31) Integer day,
                                          @NotNull @Min(1) @Max(120) Integer count,
                                          @NotNull @Positive @Money BigDecimal amount,
                                          @NotBlank String account) {}
}

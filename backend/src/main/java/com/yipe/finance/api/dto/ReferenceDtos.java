package com.yipe.finance.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.yipe.finance.entity.Account;
import com.yipe.finance.entity.Card;
import com.yipe.finance.entity.Category;
import com.yipe.finance.entity.Salary;
import com.yipe.finance.entity.TransactionType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/** Cadastros: contas, cartões, categorias, salários e metadados. */
public final class ReferenceDtos {
    private ReferenceDtos() {}

    public record AccountDto(@NotBlank String name, @NotBlank String type) {
        public static AccountDto of(Account a) { return new AccountDto(a.getNome(), a.getTipo()); }
    }

    public record CardDto(@NotBlank String name, @NotBlank String bank,
                          @NotNull @Min(1) @Max(31) Integer closingDay,
                          @NotNull @Min(1) @Max(31) Integer dueDay) {
        public static CardDto of(Card c) {
            return new CardDto(c.getNome(), c.getBanco(), c.getDiaFechamento(), c.getDiaVencimento());
        }
    }

    public record CategoryDto(@NotBlank String name) {
        public static CategoryDto of(Category c) { return new CategoryDto(c.getNome()); }
    }

    public record SalaryDto(@Schema(nullable = true) Long id, @NotBlank String name, @NotNull @Min(1) @Max(31) Integer day,
                            @NotNull @Positive @Money BigDecimal amount, @NotBlank String account) {
        public static SalaryDto of(Salary s) {
            return new SalaryDto(s.getId(), s.getNome(), s.getDia(), s.getValor(), s.getConta());
        }
    }

    public record TypeDto(String value, String label) {}

    public record MetaDto(List<TypeDto> transactionTypes) {
        public static MetaDto create() {
            return new MetaDto(Arrays.stream(TransactionType.values())
                    .map(t -> new TypeDto(t.name(), t.getDisplayName())).toList());
        }
    }
}

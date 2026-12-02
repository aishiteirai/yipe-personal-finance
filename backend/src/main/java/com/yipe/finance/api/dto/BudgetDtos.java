package com.yipe.finance.api.dto;

import com.yipe.finance.entity.BudgetSettings;
import com.yipe.finance.service.BudgetService;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class BudgetDtos {
    private BudgetDtos() {}

    /** Uma "caixa" da regra 50/30/20: necessidades, desejos ou investimentos. */
    public record Bucket(int percent, @Money BigDecimal ceiling, @Money BigDecimal spent, double usedPercent) {}

    public record BudgetView(int year, int month, @Money BigDecimal baseIncome, @Money BigDecimal realIncome,
                             @Money BigDecimal expectedIncome, Bucket needs, Bucket wants, Bucket invest,
                             List<String> needsCategories, List<String> wantsCategories,
                             List<String> allCategories) {
        public static BudgetView of(BudgetService.BudgetData b) {
            return new BudgetView(b.getYear(), b.getMonth(), b.getBaseIncome(), b.getRealIncome(),
                    b.getExpectedIncome(),
                    new Bucket(b.getPctNeeds(), b.getCeilingNeeds(), b.getSpentNeeds(), b.getPctSpentNeeds().doubleValue()),
                    new Bucket(b.getPctWants(), b.getCeilingWants(), b.getSpentWants(), b.getPctSpentWants().doubleValue()),
                    new Bucket(b.getPctInvest(), b.getCeilingInvest(), b.getSpentInvest(), b.getPctSpentInvest().doubleValue()),
                    b.getCatNeeds(), b.getCatWants(), b.getAllCategories());
        }
    }

    /**
     * Configuração salva do orçamento.
     *
     * @param baseIncome renda usada como base; null = renda real do mês (ou a prevista pelos salários)
     */
    public record BudgetSettingsDto(@NotNull @Min(0) @Max(100) Integer needsPercent,
                                    @NotNull @Min(0) @Max(100) Integer wantsPercent,
                                    @NotNull @Min(0) @Max(100) Integer investPercent,
                                    @Schema(nullable = true) @Money BigDecimal baseIncome,
                                    @NotNull List<String> needsCategories,
                                    @NotNull List<String> wantsCategories) {
        public static BudgetSettingsDto of(BudgetSettings s) {
            return new BudgetSettingsDto(s.getPctNecessidades(), s.getPctDesejos(), s.getPctInvestimentos(),
                    s.getRendaBase(), s.getCategoriasNecessidades(), s.getCategoriasDesejos());
        }
    }
}

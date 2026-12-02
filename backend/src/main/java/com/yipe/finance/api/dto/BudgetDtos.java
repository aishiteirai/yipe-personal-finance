package com.yipe.finance.api.dto;

import com.yipe.finance.service.BudgetService;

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
}

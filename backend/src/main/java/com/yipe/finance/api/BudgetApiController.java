package com.yipe.finance.api;

import com.yipe.finance.api.dto.BudgetDtos.BudgetView;
import com.yipe.finance.service.BudgetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/budget")
@Tag(name = "Orçamento")
public class BudgetApiController {

    private final BudgetService budget;

    public BudgetApiController(BudgetService budget) {
        this.budget = budget;
    }

    @Operation(summary = "Orçamento 50/30/20 do mês: teto e gasto de necessidades, desejos e investimentos")
    @GetMapping
    public BudgetView budget(@RequestParam(required = false) Integer year,
                             @RequestParam(required = false) Integer month,
                             @RequestParam(required = false) BigDecimal baseIncome,
                             @RequestParam(defaultValue = "50") int needsPercent,
                             @RequestParam(defaultValue = "30") int wantsPercent,
                             @RequestParam(defaultValue = "20") int investPercent,
                             @RequestParam(required = false) List<String> needsCategories,
                             @RequestParam(required = false) List<String> wantsCategories) {
        if (needsPercent < 0 || wantsPercent < 0 || investPercent < 0
                || needsPercent + wantsPercent + investPercent != 100) {
            throw new IllegalArgumentException("As porcentagens devem ser positivas e somar 100.");
        }
        LocalDate today = LocalDate.now();
        int y = year != null ? year : today.getYear();
        int m = month != null ? month : today.getMonthValue();
        if (m < 1 || m > 12) throw new IllegalArgumentException("Mês deve estar entre 1 e 12.");
        return BudgetView.of(budget.calculate(y, m, baseIncome, needsPercent, wantsPercent, investPercent,
                needsCategories, wantsCategories));
    }
}

package com.yipe.finance.api;

import com.yipe.finance.api.dto.BudgetDtos.BudgetSettingsDto;
import com.yipe.finance.api.dto.BudgetDtos.BudgetView;
import com.yipe.finance.entity.BudgetSettings;
import com.yipe.finance.service.BudgetService;
import com.yipe.finance.service.BudgetSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/budget")
@Tag(name = "Orçamento")
public class BudgetApiController {

    private final BudgetService budget;
    private final BudgetSettingsService settings;

    public BudgetApiController(BudgetService budget, BudgetSettingsService settings) {
        this.budget = budget;
        this.settings = settings;
    }

    @Operation(summary = "Orçamento do mês: teto e gasto de necessidades, desejos e investimentos. "
            + "Usa a configuração salva; os parâmetros opcionais a substituem só nesta consulta.")
    @GetMapping
    public BudgetView budget(@RequestParam(required = false) Integer year,
                             @RequestParam(required = false) Integer month,
                             @RequestParam(required = false) BigDecimal baseIncome,
                             @RequestParam(required = false) Integer needsPercent,
                             @RequestParam(required = false) Integer wantsPercent,
                             @RequestParam(required = false) Integer investPercent,
                             @RequestParam(required = false) List<String> needsCategories,
                             @RequestParam(required = false) List<String> wantsCategories) {
        BudgetSettings saved = settings.current();
        int needs = needsPercent != null ? needsPercent : saved.getPctNecessidades();
        int wants = wantsPercent != null ? wantsPercent : saved.getPctDesejos();
        int invest = investPercent != null ? investPercent : saved.getPctInvestimentos();
        if (needs < 0 || wants < 0 || invest < 0 || needs + wants + invest != 100) {
            throw new IllegalArgumentException("As porcentagens devem ser positivas e somar 100.");
        }
        LocalDate today = LocalDate.now();
        int y = year != null ? year : today.getYear();
        int m = month != null ? month : today.getMonthValue();
        if (m < 1 || m > 12) throw new IllegalArgumentException("Mês deve estar entre 1 e 12.");
        return BudgetView.of(budget.calculate(y, m,
                baseIncome != null ? baseIncome : saved.getRendaBase(),
                needs, wants, invest,
                needsCategories != null ? needsCategories : saved.getCategoriasNecessidades(),
                wantsCategories != null ? wantsCategories : saved.getCategoriasDesejos()));
    }

    @Operation(summary = "Configuração salva do orçamento (padrão: 50/30/20)")
    @GetMapping("/settings")
    public BudgetSettingsDto getSettings() {
        return BudgetSettingsDto.of(settings.current());
    }

    @Operation(summary = "Salva a configuração do orçamento (porcentagens somando 100, categorias de cada grupo)")
    @PutMapping("/settings")
    public BudgetSettingsDto saveSettings(@Valid @RequestBody BudgetSettingsDto body) {
        return BudgetSettingsDto.of(settings.save(body.needsPercent(), body.wantsPercent(), body.investPercent(),
                body.baseIncome(), body.needsCategories(), body.wantsCategories()));
    }
}

package com.yipe.finance.api;

import com.yipe.finance.api.dto.DashboardDtos.*;
import com.yipe.finance.entity.Transaction;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard")
public class DashboardApiController {

    private static final List<TransactionType> EXPENSES =
            List.of(TransactionType.DEBIT, TransactionType.CREDIT, TransactionType.VR);
    private static final List<TransactionType> INVESTMENTS =
            List.of(TransactionType.INVESTMENT, TransactionType.RESERVE);

    private final DashboardService dashboard;

    public DashboardApiController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @Operation(summary = "Resumo: saldo, gastos de hoje, totais e gráficos do mês (padrão: mês atual)")
    @GetMapping
    public Overview overview(@RequestParam(required = false) Integer year,
                             @RequestParam(required = false) Integer month) {
        LocalDate today = LocalDate.now();
        int y = year != null ? year : today.getYear();
        int m = month != null ? month : today.getMonthValue();
        if (m < 1 || m > 12) throw new IllegalArgumentException("Mês deve estar entre 1 e 12.");

        List<Transaction> todayTx = dashboard.getTodayTransactions();
        BigDecimal income = dashboard.sumByTypesAndMonth(List.of(TransactionType.INCOME), y, m);
        BigDecimal expenses = dashboard.sumByTypesAndMonth(EXPENSES, y, m);
        BigDecimal invested = dashboard.sumByTypesAndMonth(INVESTMENTS, y, m);

        List<Transaction> monthTx = dashboard.getTransactionsForMonth(y, m);
        List<DayAmount> daily = dashboard.getDailyExpenses(monthTx).entrySet().stream()
                .map(e -> new DayAmount(e.getKey(), e.getValue())).toList();
        List<CategoryAmount> byCategory = dashboard.getExpensesByCategory(monthTx).entrySet().stream()
                .map(e -> new CategoryAmount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(CategoryAmount::amount).reversed()).toList();
        List<Flow> flows = dashboard.getSankeyData(monthTx).stream()
                .map(l -> new Flow((String) l.get("source"), (String) l.get("target"), (BigDecimal) l.get("value")))
                .sorted(Comparator.comparing(Flow::amount).reversed()).toList();

        Map<String, List<String>> year12 = new LinkedHashMap<>();
        dashboard.getYearlyChartData(y).forEach((cat, values) ->
                year12.put(cat, values.stream().map(BigDecimal::toPlainString).toList()));

        return new Overview(y, m, dashboard.computeSaldoGeral(), dashboard.sumByTypes(INVESTMENTS),
                new Today(dashboard.computeGastoCreditoHoje(todayTx), dashboard.computeGastoDebitoHoje(todayTx)),
                new MonthTotals(income, expenses, invested, income.subtract(expenses).subtract(invested)),
                daily, byCategory, flows, year12);
    }
}

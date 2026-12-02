package com.yipe.finance.api.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public final class DashboardDtos {
    private DashboardDtos() {}

    /**
     * @param balance      saldo geral (entradas − saídas − investimentos − pagamentos de fatura)
     * @param invested     total investido + reservas
     * @param today        gastos de hoje
     * @param monthTotals  totais do mês consultado
     * @param daily        gastos por dia do mês (só dias com gasto)
     * @param byCategory   gastos do mês por categoria, do maior para o menor
     * @param flows        de onde saiu o dinheiro (conta/cartão → categoria)
     * @param yearByCategory gastos do ano por categoria, 12 valores decimais em string (jan..dez)
     */
    public record Overview(int year, int month, @Money BigDecimal balance, @Money BigDecimal invested,
                           Today today, MonthTotals monthTotals, List<DayAmount> daily, List<CategoryAmount> byCategory,
                           List<Flow> flows, Map<String, List<String>> yearByCategory) {}

    public record Today(@Money BigDecimal credit, @Money BigDecimal debit) {}

    public record MonthTotals(@Money BigDecimal income, @Money BigDecimal expenses, @Money BigDecimal invested,
                              @Money BigDecimal net) {}

    public record DayAmount(int day, @Money BigDecimal amount) {}

    public record CategoryAmount(String category, @Money BigDecimal amount) {}

    public record Flow(String source, String target, @Money BigDecimal amount) {}
}

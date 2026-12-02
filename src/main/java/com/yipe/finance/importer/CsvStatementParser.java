package com.yipe.finance.importer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Leitor de extrato em CSV que descobre as colunas pelo nome, em vez de depender de um layout fixo.
 *
 * <p>Funciona com o CSV da conta do Nubank ({@code Data,Valor,Identificador,Descrição}), da fatura do Nubank
 * ({@code date,title,amount}), com o extrato do Mercado Pago ({@code RELEASE_DATE;TRANSACTION_TYPE;
 * REFERENCE_ID;TRANSACTION_NET_AMOUNT;...}, que vem depois de um bloco de resumo) e com relatórios que trazem
 * crédito e débito em colunas separadas. Aceita separador {@code ,} ou {@code ;} e números em formato BR ou US.
 */
public final class CsvStatementParser {

    static final Set<String> DATE = Set.of("data", "date", "release_date", "data_lancamento", "data_de_lancamento",
            "data_movimento", "data_da_compra", "data_compra", "transaction_date", "data_transacao", "dt_lancamento");
    static final Set<String> DESCRIPTION = Set.of("descricao", "description", "title", "transaction_type", "historico",
            "lancamento", "estabelecimento", "detalhe", "detalhes", "titulo", "memo", "nome");
    static final Set<String> AMOUNT = Set.of("valor", "amount", "transaction_net_amount", "net_amount", "valor_r",
            "valor_rs", "valor_em_r", "valor_r$", "montante", "valor_liquido");
    static final Set<String> CREDIT = Set.of("net_credit_amount", "credito", "creditos", "entrada", "entradas");
    static final Set<String> DEBIT = Set.of("net_debit_amount", "debito", "debitos", "saida", "saidas");
    static final Set<String> ID = Set.of("identificador", "id", "reference_id", "source_id", "fitid", "codigo",
            "id_transacao", "operation_id");

    public ParsedStatement parse(String content) {
        List<String> lines = content.lines().toList();
        char separator = 0;
        int headerIndex = -1;
        Columns cols = null;

        // O cabeçalho pode não ser a primeira linha (o Mercado Pago coloca um resumo de saldos antes).
        for (int i = 0; i < Math.min(lines.size(), 40) && cols == null; i++) {
            String line = lines.get(i);
            if (line.isBlank()) continue;
            char sep = guessSeparator(line);
            Columns candidate = Columns.detect(splitLine(line, sep));
            if (candidate != null) {
                cols = candidate;
                separator = sep;
                headerIndex = i;
            }
        }
        if (cols == null) {
            throw new StatementFormatException("Não encontrei as colunas de data, descrição e valor neste CSV. "
                    + "Exporte o extrato do banco em CSV ou OFX.");
        }

        List<StatementEntry> entries = new ArrayList<>();
        int skipped = 0;
        for (int i = headerIndex + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) continue;
            String[] cells = splitLine(line, separator);
            try {
                LocalDate data = Dates.parse(cell(cells, cols.date));
                BigDecimal valor;
                if (cols.amount >= 0) {
                    valor = Amounts.parse(cell(cells, cols.amount));
                } else {
                    BigDecimal credit = optionalAmount(cell(cells, cols.credit));
                    BigDecimal debit = optionalAmount(cell(cells, cols.debit));
                    valor = credit.subtract(debit.abs());
                }
                String descricao = cell(cells, cols.description).trim();
                if (descricao.isEmpty()) descricao = "Sem descrição";
                String id = cols.id >= 0 ? cell(cells, cols.id).trim() : "";
                entries.add(new StatementEntry(data, descricao, valor, id.isEmpty() ? null : id));
            } catch (RuntimeException e) {
                skipped++;                      // linhas de total/resumo ou quebradas
            }
        }
        if (entries.isEmpty()) {
            throw new StatementFormatException("O CSV não tem nenhuma linha com data e valor válidos.");
        }
        return new ParsedStatement("CSV (" + cols.label + ")", cols.looksLikeCard, entries, skipped);
    }

    private static BigDecimal optionalAmount(String s) {
        return s == null || s.isBlank() ? BigDecimal.ZERO : Amounts.parse(s);
    }

    private static String cell(String[] cells, int index) {
        if (index < 0 || index >= cells.length) throw new IllegalArgumentException("coluna ausente");
        return cells[index];
    }

    static char guessSeparator(String line) {
        long semicolons = line.chars().filter(c -> c == ';').count();
        long commas = line.chars().filter(c -> c == ',').count();
        long tabs = line.chars().filter(c -> c == '\t').count();
        if (tabs > semicolons && tabs > commas) return '\t';
        return semicolons >= commas && semicolons > 0 ? ';' : ',';
    }

    static String[] splitLine(String line, char separator) {
        List<String> cols = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == separator && !inQuotes) {
                cols.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        cols.add(current.toString().trim());
        return cols.toArray(new String[0]);
    }

    private record Columns(int date, int description, int amount, int credit, int debit, int id,
                           boolean looksLikeCard, String label) {

        static Columns detect(String[] header) {
            int date = -1, desc = -1, amount = -1, credit = -1, debit = -1, id = -1;
            boolean hasTitle = false;
            for (int i = 0; i < header.length; i++) {
                String key = Text.columnKey(header[i].replace("﻿", ""));
                if (date < 0 && DATE.contains(key)) date = i;
                else if (desc < 0 && DESCRIPTION.contains(key)) { desc = i; hasTitle |= key.equals("title"); }
                else if (amount < 0 && AMOUNT.contains(key)) amount = i;
                else if (credit < 0 && CREDIT.contains(key)) credit = i;
                else if (debit < 0 && DEBIT.contains(key)) debit = i;
                else if (id < 0 && ID.contains(key)) id = i;
            }
            boolean hasValue = amount >= 0 || (credit >= 0 && debit >= 0);
            if (date < 0 || desc < 0 || !hasValue) return null;
            String label = String.join(", ", java.util.Arrays.stream(header).map(String::trim).toList());
            if (label.length() > 80) label = label.substring(0, 77) + "...";
            return new Columns(date, desc, amount, credit, debit, id, hasTitle, label);
        }
    }
}

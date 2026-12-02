package com.yipe.finance.service;

import com.yipe.finance.entity.Transaction;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

@Service
public class ImportExportService {

    private final TransactionRepository repository;

    public ImportExportService(TransactionRepository repository) {
        this.repository = repository;
    }

    public String exportCsv() {
        List<Transaction> all = repository.findAll();
        StringBuilder csv = new StringBuilder("data,descricao,valor,tipo,categoria,conta,parcela\n");
        for (Transaction t : all) {
            csv.append(escapeCsv(t.getData().toString())).append(",");
            csv.append(escapeCsv(t.getDescricao())).append(",");
            csv.append(escapeCsv(t.getValor().toString())).append(",");
            csv.append(escapeCsv(t.getTipo().name())).append(",");
            csv.append(escapeCsv(t.getCategoria() != null ? t.getCategoria() : "")).append(",");
            csv.append(escapeCsv(t.getConta())).append(",");
            csv.append(escapeCsv(t.getParcela() != null ? t.getParcela() : "Única")).append("\n");
        }
        return csv.toString();
    }

    public List<String[]> parsePreview(List<String[]> rows) {
        return rows.stream().limit(10).toList();
    }

    /**
     * Importa as linhas, pulando as que já existem no banco.
     *
     * <p>Duplicata = mesma data, descrição, valor, tipo e conta. Compras idênticas legítimas (dois cafés no mesmo
     * dia) continuam funcionando: para cada chave só é importada a quantidade que o arquivo traz <i>a mais</i>
     * do que o banco já tem. Reimportar o mesmo arquivo, portanto, não duplica nada.
     */
    @Transactional
    public ImportResult confirmImport(List<String[]> rows) {
        int errors = 0;
        List<Transaction> parsed = new ArrayList<>();

        for (String[] cols : rows) {
            try {
                Transaction t = new Transaction();
                t.setData(LocalDate.parse(cols[0]));
                t.setDescricao(cols[1]);
                t.setValor(new BigDecimal(cols[2]));
                t.setTipo(TransactionType.valueOf(cols[3]));
                t.setCategoria(cols.length > 4 && !cols[4].isBlank() ? cols[4] : null);
                t.setConta(cols[5]);
                t.setParcela(cols.length > 6 && !cols[6].isBlank() ? cols[6] : "Única");
                parsed.add(t);
            } catch (Exception e) {
                errors++;
            }
        }

        if (parsed.isEmpty()) {
            return new ImportResult(0, errors, 0);
        }

        LocalDate min = parsed.stream().map(Transaction::getData).min(LocalDate::compareTo).orElseThrow();
        LocalDate max = parsed.stream().map(Transaction::getData).max(LocalDate::compareTo).orElseThrow();
        Map<String, Integer> alreadyInDb = new HashMap<>();
        for (Transaction existing : repository.findByDataBetweenOrderByDataDesc(min, max)) {
            alreadyInDb.merge(dedupKey(existing), 1, Integer::sum);
        }

        List<Transaction> batch = new ArrayList<>();
        int skipped = 0;
        for (Transaction t : parsed) {
            String key = dedupKey(t);
            int remainingInDb = alreadyInDb.getOrDefault(key, 0);
            if (remainingInDb > 0) {
                alreadyInDb.put(key, remainingInDb - 1);
                skipped++;
            } else {
                batch.add(t);
            }
        }

        if (!batch.isEmpty()) {
            repository.saveAll(batch);
        }

        return new ImportResult(batch.size(), errors, skipped);
    }

    static String dedupKey(Transaction t) {
        return t.getData() + "|" + normalize(t.getDescricao()) + "|" + t.getValor().stripTrailingZeros().toPlainString()
                + "|" + t.getTipo() + "|" + normalize(t.getConta());
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public List<String[]> parseRows(java.io.BufferedReader reader) throws Exception {
        List<String[]> rows = new ArrayList<>();
        String header = reader.readLine();
        if (header == null) return rows;

        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isBlank()) continue;
            String[] cols = parseCsvLine(line);
            if (cols.length >= 6) {
                rows.add(cols);
            }
        }
        return rows;
    }

    private String escapeCsv(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private String[] parseCsvLine(String line) {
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
            } else if (c == ',' && !inQuotes) {
                cols.add(current.toString().trim());
                current = new StringBuilder();
            } else {
                current.append(c);
            }
        }
        cols.add(current.toString().trim());
        return cols.toArray(new String[0]);
    }

    public record ImportResult(int imported, int errors, int skipped) {
        public ImportResult(int imported, int errors) {
            this(imported, errors, 0);
        }
    }
}

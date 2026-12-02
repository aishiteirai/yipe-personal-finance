package com.yipe.finance.service;

import com.yipe.finance.entity.Account;
import com.yipe.finance.entity.Transaction;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.importer.ParsedStatement;
import com.yipe.finance.importer.StatementEntry;
import com.yipe.finance.importer.StatementFormatException;
import com.yipe.finance.importer.StatementReader;
import com.yipe.finance.importer.Text;
import com.yipe.finance.repository.AccountRepository;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Importa extratos de banco (OFX/CSV do Itaú, Nubank, Mercado Pago...) em duas etapas:
 * {@link #prepare} lê o arquivo e monta uma prévia com tipo, categoria e duplicatas sugeridos;
 * {@link #confirm} grava só as linhas que o usuário manteve, com os ajustes feitos na prévia.
 */
@Service
public class StatementImportService {

    // Regras aplicadas sobre a descrição sem acento e minúscula.
    private static final Pattern CARD_PAYMENT = Pattern.compile("pagamento|pgto|pagto|pag fatura");
    private static final Pattern INVOICE_PAYMENT = Pattern.compile(
            "fatura|pagamento (de |do )?cart|pagto cart|pgto cart|pag cart|cartao de credito");
    private static final Pattern INVESTMENT = Pattern.compile(
            "aplicacao|investimento|\\brdb\\b|\\bcdb\\b|tesouro|poupanca|guardad|caixinha|cofrinho|dinheiro guardado");
    private static final Pattern REDEMPTION = Pattern.compile("resgate|resgatad|retirad[oa] d[ao] (caixinha|cofrinho)");
    private static final Pattern INSTALLMENT = Pattern.compile("(?i)parcela\\s*(\\d{1,2})\\s*(?:/|de)\\s*(\\d{1,2})");
    private static final Pattern TRAILING_INSTALLMENT = Pattern.compile("\\s(\\d{2})/(\\d{2})\\s*$");
    private static final Pattern NUBANK_PIX = Pattern.compile(
            "(?i)^transfer[eê]ncia (enviada|recebida) pelo pix\\s*-\\s*([^-]+?)\\s*(?:-.*)?$");

    private final StatementReader reader;
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CardRepository cardRepository;
    private final CategorySuggester categorySuggester;

    public StatementImportService(StatementReader reader, TransactionRepository transactionRepository,
                                  AccountRepository accountRepository, CardRepository cardRepository,
                                  CategorySuggester categorySuggester) {
        this.reader = reader;
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.cardRepository = cardRepository;
        this.categorySuggester = categorySuggester;
    }

    /** Uma linha da prévia. {@code tipo == null} significa "não importar" (ex.: pagamento recebido no cartão). */
    public record Candidate(int index, LocalDate data, String descricao, BigDecimal valor, TransactionType tipo,
                            String categoria, String parcela, String idExterno, boolean duplicada,
                            String observacao) implements Serializable {
        public boolean incluidaPorPadrao() { return tipo != null && !duplicada; }
    }

    public record Preview(String conta, boolean cartao, String formato, int linhasIgnoradas,
                          List<Candidate> candidatos) implements Serializable {
        public long totalIncluidas() { return candidatos.stream().filter(Candidate::incluidaPorPadrao).count(); }
        public long totalDuplicadas() { return candidatos.stream().filter(Candidate::duplicada).count(); }
    }

    public record Result(int importadas, int ignoradas) {}

    public Preview prepare(byte[] bytes, String filename, String conta) {
        boolean cartao = cardRepository.existsById(conta);
        Optional<Account> account = accountRepository.findById(conta);
        if (!cartao && account.isEmpty()) {
            throw new StatementFormatException("Escolha uma conta ou cartão cadastrado em Configurações.");
        }
        boolean vr = account.map(a -> Text.fold(a.getTipo()).contains("vr")
                || Text.fold(a.getTipo()).contains("refeicao")).orElse(false);

        ParsedStatement statement = reader.read(bytes, filename);
        List<StatementEntry> entries = statement.entries();

        // Faturas exportadas em CSV costumam trazer compras como valor positivo; OFX de cartão, negativo.
        // Normaliza para: negativo = compra.
        if (cartao) {
            long positives = entries.stream().filter(e -> e.valor().signum() > 0).count();
            long negatives = entries.stream().filter(e -> e.valor().signum() < 0).count();
            if (positives > negatives) {
                entries = entries.stream()
                        .map(e -> new StatementEntry(e.data(), e.descricao(), e.valor().negate(), e.idExterno()))
                        .toList();
            }
        }

        Function<String, String> suggest = categorySuggester.forImport();
        Set<String> existingIds = existingExternalIds(conta, entries);
        Map<String, Integer> existingByKey = existingByKey(conta, entries);
        Set<String> seenIds = new HashSet<>();

        List<Candidate> candidates = new ArrayList<>();
        int index = 0;
        for (StatementEntry e : entries) {
            String descricao = cleanDescription(e.descricao());
            Classification c = cartao ? classifyCard(e.valor(), descricao) : classifyAccount(e.valor(), descricao, vr);

            boolean duplicada;
            if (e.idExterno() != null) {
                duplicada = existingIds.contains(e.idExterno()) || !seenIds.add(e.idExterno());
            } else {
                String key = dedupKey(e.data(), descricao, c.valor());
                int remaining = existingByKey.getOrDefault(key, 0);
                duplicada = remaining > 0;
                if (duplicada) existingByKey.put(key, remaining - 1);
            }

            String categoria = isExpense(c.tipo()) ? suggest.apply(descricao) : null;
            candidates.add(new Candidate(index++, e.data(), descricao, c.valor(), c.tipo(), categoria,
                    installment(descricao, cartao), e.idExterno(),
                    duplicada, duplicada ? "Já importado antes" : c.observacao()));
        }
        candidates.sort(Comparator.comparing(Candidate::data).thenComparing(Candidate::index));
        return new Preview(conta, cartao, statement.formato(), statement.linhasIgnoradas(), candidates);
    }

    /**
     * Grava as linhas escolhidas.
     *
     * @param incluir    índices marcados na prévia
     * @param tipos      tipo escolhido por índice (ausente = o sugerido; null = não importar)
     * @param categorias categoria escolhida por índice (vazio = sem categoria)
     */
    @Transactional
    public Result confirm(Preview preview, Set<Integer> incluir, Map<Integer, TransactionType> tipos,
                          Map<Integer, String> categorias) {
        // Protege contra confirmar duas vezes a mesma prévia (duplo clique, voltar do navegador).
        Set<String> alreadyThere = existingExternalIds(preview.conta(), preview.candidatos().stream()
                .map(c -> new StatementEntry(c.data(), c.descricao(), c.valor(), c.idExterno())).toList());

        List<Transaction> batch = new ArrayList<>();
        for (Candidate c : preview.candidatos()) {
            if (!incluir.contains(c.index())) continue;
            TransactionType tipo = tipos.containsKey(c.index()) ? tipos.get(c.index()) : c.tipo();
            if (tipo == null) continue;
            if (c.idExterno() != null && alreadyThere.contains(c.idExterno())) continue;

            Transaction t = new Transaction();
            t.setData(c.data());
            t.setDescricao(c.descricao());
            // Estorno no cartão é um CREDIT negativo (abate da fatura e dos gastos); nos demais tipos, valor positivo.
            t.setValor(tipo == TransactionType.CREDIT ? c.valor() : c.valor().abs());
            t.setTipo(tipo);
            String categoria = categorias.getOrDefault(c.index(), c.categoria());
            t.setCategoria(categoria == null || categoria.isBlank() ? null : categoria);
            t.setConta(preview.conta());
            t.setParcela(c.parcela());
            t.setIdExterno(c.idExterno());
            batch.add(t);
        }
        transactionRepository.saveAll(batch);
        return new Result(batch.size(), preview.candidatos().size() - batch.size());
    }

    // ---------------- classificação ----------------

    private record Classification(TransactionType tipo, BigDecimal valor, String observacao) {}

    static Classification classifyCard(BigDecimal signed, String descricao) {
        String d = Text.fold(descricao);
        if (signed.signum() < 0) return new Classification(TransactionType.CREDIT, signed.abs(), null);
        if (signed.signum() == 0) return new Classification(null, signed, "Valor zero");
        if (CARD_PAYMENT.matcher(d).find()) {
            return new Classification(null, signed, "Pagamento da fatura: registre pela conta que pagou");
        }
        return new Classification(TransactionType.CREDIT, signed.negate(), "Estorno/crédito: abate da fatura");
    }

    static Classification classifyAccount(BigDecimal signed, String descricao, boolean vr) {
        String d = Text.fold(descricao);
        BigDecimal abs = signed.abs();
        if (signed.signum() == 0) return new Classification(null, abs, "Valor zero");
        if (signed.signum() < 0) {
            if (INVOICE_PAYMENT.matcher(d).find()) {
                return new Classification(TransactionType.INVOICE_PAYMENT, abs, "Pagamento de fatura: não conta como gasto");
            }
            if (INVESTMENT.matcher(d).find()) {
                return new Classification(TransactionType.INVESTMENT, abs, "Aplicação/investimento");
            }
            return new Classification(vr ? TransactionType.VR : TransactionType.DEBIT, abs, null);
        }
        if (REDEMPTION.matcher(d).find()) {
            return new Classification(TransactionType.ADJUSTMENT_INCOME, abs, "Resgate: volta ao saldo sem contar como receita");
        }
        return new Classification(TransactionType.INCOME, abs, null);
    }

    private static boolean isExpense(TransactionType tipo) {
        return tipo == TransactionType.DEBIT || tipo == TransactionType.CREDIT || tipo == TransactionType.VR;
    }

    /** "Transferência enviada pelo Pix - JOÃO SILVA - •••.123.456-•• - NU PAGAMENTOS..." → "Pix enviado - JOÃO SILVA". */
    static String cleanDescription(String raw) {
        String s = raw == null ? "" : raw.replaceAll("\\s+", " ").trim();
        Matcher pix = NUBANK_PIX.matcher(s);
        if (pix.matches()) {
            s = (pix.group(1).equalsIgnoreCase("enviada") ? "Pix enviado - " : "Pix recebido - ") + pix.group(2).trim();
        }
        if (s.isEmpty()) s = "Sem descrição";
        return s.length() > 255 ? s.substring(0, 255) : s;
    }

    static String installment(String descricao, boolean cartao) {
        Matcher m = INSTALLMENT.matcher(descricao);
        boolean found = m.find();
        if (!found && cartao) {
            // Cartões costumam pôr a parcela no fim: "LOJA X 03/10".
            m = TRAILING_INSTALLMENT.matcher(descricao);
            found = m.find();
        }
        if (!found) return "Única";
        int k = Integer.parseInt(m.group(1));
        int n = Integer.parseInt(m.group(2));
        return (k >= 1 && n >= 2 && k <= n) ? k + "/" + n : "Única";
    }

    // ---------------- duplicatas ----------------

    private Set<String> existingExternalIds(String conta, List<StatementEntry> entries) {
        List<String> ids = entries.stream().map(StatementEntry::idExterno).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Set.of();
        Set<String> found = new HashSet<>();
        // Consulta em lotes para não estourar o limite de parâmetros do IN.
        for (int i = 0; i < ids.size(); i += 500) {
            found.addAll(transactionRepository.findExistingIdsExternos(conta, ids.subList(i, Math.min(ids.size(), i + 500))));
        }
        return found;
    }

    /** Para linhas sem ID do banco: conta quantos lançamentos iguais (data, descrição, valor) já existem. */
    private Map<String, Integer> existingByKey(String conta, List<StatementEntry> entries) {
        if (entries.stream().allMatch(e -> e.idExterno() != null)) return new HashMap<>();
        LocalDate min = entries.stream().map(StatementEntry::data).min(LocalDate::compareTo).orElseThrow();
        LocalDate max = entries.stream().map(StatementEntry::data).max(LocalDate::compareTo).orElseThrow();
        Map<String, Integer> counts = new HashMap<>();
        for (Transaction t : transactionRepository.findByDataBetweenOrderByDataDesc(min, max)) {
            if (conta.equals(t.getConta())) {
                counts.merge(dedupKey(t.getData(), t.getDescricao(), t.getValor()), 1, Integer::sum);
            }
        }
        return counts;
    }

    static String dedupKey(LocalDate data, String descricao, BigDecimal valor) {
        return data + "|" + Text.fold(descricao) + "|" + valor.abs().stripTrailingZeros().toPlainString();
    }
}

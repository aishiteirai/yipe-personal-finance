package com.yipe.finance.service;

import com.yipe.finance.entity.Category;
import com.yipe.finance.entity.Transaction;
import com.yipe.finance.importer.Text;
import com.yipe.finance.repository.CategoryRepository;
import com.yipe.finance.repository.TransactionRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;

/**
 * Sugere a categoria de um lançamento importado.
 *
 * <ol>
 *   <li><b>Histórico</b>: se você já categorizou o mesmo estabelecimento/pessoa, usa a categoria mais recente.
 *       Corrigir a categoria de um lançamento (no Extrato ou na prévia da importação) ensina as próximas.</li>
 *   <li><b>Palavras-chave</b>: um dicionário simples (iFood → Alimentação, Uber → Transporte...), aplicado só
 *       quando uma categoria com aquele nome existe no seu cadastro.</li>
 * </ol>
 */
@Service
public class CategorySuggester {

    /** Nomes de categoria aceitos (sem acento, minúsculo) → palavras-chave. Ordem importa: a primeira vence. */
    private static final List<Map.Entry<List<String>, List<String>>> KEYWORDS = List.of(
            Map.entry(List.of("alimentacao", "comida", "restaurantes", "delivery"), List.of(
                    "ifood", "uber eats", "ubereats", "rappi", "ze delivery", "restaurante", "lanchonete", "padaria",
                    "pizzaria", "pizza", "burger", "mcdonald", "mc donald", "bk ", "subway", "outback", "starbucks",
                    "cafe", "acai", "sorveteria", "hortifruti")),
            // Antes de compras: "Amazon Prime" é assinatura, não compra.
            Map.entry(List.of("lazer", "assinaturas", "entretenimento"), List.of(
                    "netflix", "spotify", "disney", "prime video", "amazon prime", "hbo", "max.com", "globoplay",
                    "youtube", "deezer", "apple.com", "steam", "playstation", "xbox", "nintendo", "cinema", "ingresso",
                    "sympla", "eventim", "cinemark", "kinoplex")),
            // Antes da regra de supermercado: "Mercado Livre" não é mercado.
            Map.entry(List.of("compras", "bobeiras", "shopping"), List.of(
                    "amazon", "mercado livre", "mercadolivre", "shopee", "aliexpress", "shein", "magalu",
                    "magazine luiza", "americanas", "casas bahia", "renner", "riachuelo", "c&a", "zara", "kabum")),
            Map.entry(List.of("mercado", "supermercado", "alimentacao"), List.of(
                    "supermercado", "mercado", "carrefour", "assai", "atacadao", "pao de acucar", "extra ",
                    "sams club", "makro", "atacarejo", "oxxo", "minuto pao")),
            Map.entry(List.of("transporte", "mobilidade", "carro"), List.of(
                    "uber", "99app", "99 app", "99pop", "99 pop", "99 taxi", "cabify", "indrive", "posto", "shell",
                    "ipiranga", "petrobras", "br mania", "combustivel", "estacionamento", "estapar", "metro",
                    "sptrans", "bilhete unico", "top ", "sem parar", "veloe", "conectcar", "taggy", "pedagio")),
            Map.entry(List.of("saude", "farmacia"), List.of(
                    "farmacia", "drogaria", "drogasil", "droga raia", "raia", "pague menos", "panvel", "hospital",
                    "laboratorio", "clinica", "dentista", "unimed", "amil", "hapvida", "smart fit", "smartfit")),
            Map.entry(List.of("moradia", "casa", "contas"), List.of(
                    "aluguel", "condominio", "enel", "light ", "cemig", "copel", "sabesp", "comgas", "naturgy", "claro",
                    "vivo", "tim ", "oi ", "net ", "internet")),
            Map.entry(List.of("educacao", "estudos"), List.of(
                    "udemy", "alura", "coursera", "escola", "faculdade", "curso", "livraria"))
    );

    private static final List<String> NOISE_PREFIXES = List.of(
            "transferencia enviada pelo pix", "transferencia recebida pelo pix", "pix enviado", "pix recebido",
            "compra no debito via nupay", "compra no debito", "compra no credito", "pagamento de boleto efetuado",
            "pagamento efetuado", "pag*", "pg *", "pgto", "ec *", "mp *", "mercadopago*", "mercado pago*");

    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;

    public CategorySuggester(TransactionRepository transactionRepository, CategoryRepository categoryRepository) {
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
    }

    /** Prepara o sugestor para uma importação (lê histórico e categorias uma única vez). */
    public Function<String, String> forImport() {
        Map<String, String> categoriesByFold = new HashMap<>();
        for (Category c : categoryRepository.findAll()) categoriesByFold.put(Text.fold(c.getNome()), c.getNome());

        Map<String, String> history = new HashMap<>();
        for (Transaction t : transactionRepository.findCategorizedSince(LocalDate.now().minusYears(2))) {
            String key = merchantKey(t.getDescricao());
            // Lista vem do mais recente para o mais antigo: o primeiro visto é o mais recente.
            if (!key.isEmpty() && categoriesByFold.containsKey(Text.fold(t.getCategoria()))) {
                history.putIfAbsent(key, t.getCategoria());
            }
        }
        return descricao -> suggest(descricao, history, categoriesByFold);
    }

    static String suggest(String descricao, Map<String, String> history, Map<String, String> categoriesByFold) {
        String fromHistory = history.get(merchantKey(descricao));
        if (fromHistory != null) return fromHistory;

        String folded = " " + Text.fold(descricao) + " ";
        for (Map.Entry<List<String>, List<String>> rule : KEYWORDS) {
            String category = rule.getKey().stream().map(categoriesByFold::get).filter(Objects::nonNull)
                    .findFirst().orElse(null);
            if (category == null) continue;
            for (String kw : rule.getValue()) {
                if (folded.contains(" " + kw) || folded.contains("*" + kw)) return category;
            }
        }
        return null;
    }

    /**
     * Chave do "estabelecimento": tira prefixos de Pix/compra, números, parcelas e pontuação e fica com as
     * três primeiras palavras. "Transferência enviada pelo Pix - JOÃO SILVA - •••.123..." → "joao silva".
     */
    static String merchantKey(String descricao) {
        String s = Text.fold(descricao);
        for (String prefix : NOISE_PREFIXES) {
            if (s.startsWith(prefix)) {
                s = s.substring(prefix.length());
                break;
            }
        }
        s = s.replaceAll("parcela\\s*\\d+\\s*/\\s*\\d+", " ")
                .replaceAll("\\d+", " ")
                .replaceAll("[^a-z ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        String[] tokens = Arrays.stream(s.split(" ")).filter(t -> t.length() >= 2).limit(3).toArray(String[]::new);
        return String.join(" ", tokens);
    }
}

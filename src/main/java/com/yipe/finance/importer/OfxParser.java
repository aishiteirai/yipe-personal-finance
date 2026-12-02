package com.yipe.finance.importer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Leitor de OFX tolerante: aceita OFX 1.x (SGML, sem tags de fechamento, comum no Itaú e no Nubank)
 * e OFX 2.x (XML). Lê extrato de conta (STMTRS) e de cartão (CCSTMTRS).
 */
public final class OfxParser {

    private static final Pattern TRANSACTION = Pattern.compile("<STMTTRN>(.*?)(?=</STMTTRN>|<STMTTRN>|</BANKTRANLIST>|$)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LEAF = Pattern.compile("<([A-Za-z0-9.]+)>([^<\\r\\n]*)");

    public static boolean looksLikeOfx(String content) {
        String head = content.length() > 2000 ? content.substring(0, 2000) : content;
        return head.contains("OFXHEADER") || head.toUpperCase().contains("<OFX>");
    }

    public ParsedStatement parse(String content) {
        String upper = content.toUpperCase();
        boolean card = upper.contains("<CCSTMTRS>") || upper.contains("<CREDITCARDMSGSRSV1>");

        List<StatementEntry> entries = new ArrayList<>();
        int skipped = 0;
        Matcher tx = TRANSACTION.matcher(content);
        while (tx.find()) {
            Map<String, String> fields = leaves(tx.group(1));
            try {
                LocalDate data = Dates.parse(fields.get("DTPOSTED"));
                BigDecimal valor = Amounts.parse(fields.get("TRNAMT"));
                String descricao = describe(fields);
                String id = blankToNull(fields.get("FITID"));
                if (id == null) id = blankToNull(fields.get("CHECKNUM"));
                entries.add(new StatementEntry(data, descricao, valor, id));
            } catch (RuntimeException e) {
                skipped++;
            }
        }
        if (entries.isEmpty() && skipped == 0) {
            throw new StatementFormatException("O arquivo OFX não tem nenhuma transação.");
        }
        return new ParsedStatement(card ? "OFX (cartão de crédito)" : "OFX (conta)", card, entries, skipped);
    }

    private static Map<String, String> leaves(String block) {
        Map<String, String> fields = new HashMap<>();
        Matcher m = LEAF.matcher(block);
        while (m.find()) {
            String value = unescape(m.group(2).trim());
            if (!value.isEmpty()) fields.putIfAbsent(m.group(1).toUpperCase(), value);
        }
        return fields;
    }

    /** MEMO costuma ter o detalhe; NAME o estabelecimento. Usa os dois quando são diferentes. */
    private static String describe(Map<String, String> f) {
        String name = blankToNull(f.get("NAME"));
        String memo = blankToNull(f.get("MEMO"));
        if (name != null && memo != null && !Text.fold(memo).contains(Text.fold(name))) {
            return name + " - " + memo;
        }
        if (memo != null) return memo;
        if (name != null) return name;
        return "Sem descrição";
    }

    private static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&apos;", "'")
                .replace("&quot;", "\"");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}

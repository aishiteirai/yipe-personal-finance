package com.yipe.finance.importer;

import java.math.BigDecimal;

/** Lê valores monetários nos formatos brasileiro ("-1.234,56") e americano ("-1234.56"). */
public final class Amounts {

    private Amounts() {}

    public static BigDecimal parse(String raw) {
        if (raw == null) throw new NumberFormatException("valor vazio");
        String s = raw.replace(' ', ' ').replaceAll("(?i)r\\$", "").replace(" ", "").trim();
        boolean negative = false;
        if (s.startsWith("(") && s.endsWith(")")) {
            negative = true;
            s = s.substring(1, s.length() - 1);
        }
        if (s.endsWith("-")) {               // "50,00-" (alguns extratos)
            negative = !negative;
            s = s.substring(0, s.length() - 1);
        }
        if (s.startsWith("+")) s = s.substring(1);
        if (s.startsWith("-")) {
            negative = !negative;
            s = s.substring(1);
        }
        if (s.isEmpty()) throw new NumberFormatException("valor vazio: " + raw);

        int lastComma = s.lastIndexOf(',');
        int lastDot = s.lastIndexOf('.');
        if (lastComma >= 0 && lastDot >= 0) {
            // O separador que aparece por último é o decimal.
            if (lastComma > lastDot) s = s.replace(".", "").replace(',', '.');
            else s = s.replace(",", "");
        } else if (lastComma >= 0) {
            s = s.replace(".", "").replace(',', '.');
        } else if (lastDot >= 0 && s.indexOf('.') != lastDot) {
            s = s.replace(".", "");          // "1.234.567" -> milhares
        } else if (lastDot >= 0 && s.length() - lastDot - 1 == 3 && !s.substring(0, lastDot).isEmpty()
                && s.substring(0, lastDot).length() <= 3 && !s.startsWith("0")) {
            s = s.replace(".", "");          // "1.234" -> 1234 (milhar brasileiro)
        }
        BigDecimal value = new BigDecimal(s);
        return negative ? value.negate() : value;
    }
}

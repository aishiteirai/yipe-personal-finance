package com.yipe.finance.importer;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Datas nos formatos que os bancos exportam: 31/12/2026, 31-12-2026, 2026-12-31, 20261231 (OFX), ISO com hora. */
public final class Dates {

    private Dates() {}

    private static final Pattern ISO = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})");
    private static final Pattern BR = Pattern.compile("^(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d{2})(?!\\d)");
    private static final Pattern OFX = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})");

    public static LocalDate parse(String raw) {
        if (raw == null) throw new DateTimeParseException("data vazia", "", 0);
        String s = raw.trim();
        try {
            Matcher m = ISO.matcher(s);
            if (m.find()) return LocalDate.of(i(m, 1), i(m, 2), i(m, 3));
            m = BR.matcher(s);
            if (m.find()) {
                int year = i(m, 3);
                if (year < 100) year += 2000;
                return LocalDate.of(year, i(m, 2), i(m, 1));
            }
            m = OFX.matcher(s);
            if (m.find()) return LocalDate.of(i(m, 1), i(m, 2), i(m, 3));
        } catch (java.time.DateTimeException e) {
            throw new DateTimeParseException("data inválida: " + raw, s, 0);
        }
        throw new DateTimeParseException("data não reconhecida: " + raw, s, 0);
    }

    public static boolean looksLikeDate(String raw) {
        try {
            parse(raw);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static int i(Matcher m, int g) { return Integer.parseInt(m.group(g)); }
}

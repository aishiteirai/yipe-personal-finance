package com.yipe.finance.importer;

import java.text.Normalizer;
import java.util.Locale;

/** Normalização de texto para comparar descrições e nomes de colunas sem acento/caixa. */
public final class Text {

    private Text() {}

    /** "Descrição  R$" -> "descricao r$" (sem acentos, minúsculo, espaços simples). */
    public static String fold(String s) {
        if (s == null) return "";
        String noAccents = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return noAccents.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** Nome de coluna normalizado: "Data de Lançamento" -> "data_de_lancamento". */
    public static String columnKey(String s) {
        return fold(s).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }
}

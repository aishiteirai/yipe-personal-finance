package com.yipe.finance.importer;

import java.util.List;

/**
 * Resultado da leitura de um arquivo de extrato.
 *
 * @param formato       descrição legível do formato detectado (ex.: "OFX (cartão de crédito)")
 * @param pareceCartao  o próprio arquivo indica que é fatura de cartão (OFX CCSTMTRS, CSV da fatura do Nubank)
 * @param linhasIgnoradas linhas que não puderam ser lidas (resumos, totais, linhas quebradas)
 */
public record ParsedStatement(String formato, boolean pareceCartao, List<StatementEntry> entries, int linhasIgnoradas) {
}

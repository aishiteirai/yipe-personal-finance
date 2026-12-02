package com.yipe.finance.importer;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Uma linha do extrato como o banco informou.
 *
 * @param valor      com sinal: negativo = saída/compra, positivo = entrada/estorno (para cartões o sinal é
 *                   normalizado depois, pois cada banco usa uma convenção)
 * @param idExterno  identificador do banco (FITID, "Identificador", REFERENCE_ID), ou null
 */
public record StatementEntry(LocalDate data, String descricao, BigDecimal valor, String idExterno)
        implements Serializable {
}

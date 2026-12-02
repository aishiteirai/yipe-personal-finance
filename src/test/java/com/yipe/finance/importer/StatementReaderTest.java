package com.yipe.finance.importer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class StatementReaderTest {

    private final StatementReader reader = new StatementReader();

    public static byte[] fixture(String name) throws IOException {
        try (InputStream in = StatementReaderTest.class.getResourceAsStream("/extratos/" + name)) {
            return in.readAllBytes();
        }
    }

    @Nested
    @DisplayName("OFX")
    class Ofx {

        @Test
        @DisplayName("Itaú conta: OFX SGML em Windows-1252, sem tags de fechamento")
        void itauConta() throws IOException {
            ParsedStatement s = reader.read(fixture("itau-conta.ofx"), "extrato.ofx");

            assertThat(s.pareceCartao()).isFalse();
            assertThat(s.entries()).hasSize(5);
            StatementEntry salario = s.entries().get(0);
            assertThat(salario.data()).isEqualTo(LocalDate.of(2026, 3, 5));
            assertThat(salario.valor()).isEqualByComparingTo("5000.00");
            assertThat(salario.idExterno()).isEqualTo("ITAU0001");
            // Acentos do Windows-1252 preservados
            assertThat(s.entries().get(1).descricao()).isEqualTo("PIX TRANSF PADARIA SÃO JOÃO");
            assertThat(s.entries().get(1).valor()).isEqualByComparingTo("-45.90");
        }

        @Test
        @DisplayName("Itaú cartão: CCSTMTRS é reconhecido como fatura")
        void itauCartao() throws IOException {
            ParsedStatement s = reader.read(fixture("itau-cartao.ofx"), "fatura.ofx");

            assertThat(s.pareceCartao()).isTrue();
            assertThat(s.formato()).contains("cartão");
            assertThat(s.entries()).extracting(StatementEntry::idExterno)
                    .containsExactly("CC001", "CC002", "CC003", "CC004");
        }

        @Test
        @DisplayName("Nubank: OFX 2 (XML) com entidades HTML")
        void nubankXml() throws IOException {
            ParsedStatement s = reader.read(fixture("nubank-conta.ofx"), "nubank.ofx");

            assertThat(s.entries()).hasSize(2);
            assertThat(s.entries().get(0).descricao()).isEqualTo("Compra no débito - 99 TAXI & CIA");
            assertThat(s.entries().get(0).valor()).isEqualByComparingTo("-15.00");
            assertThat(s.entries().get(0).data()).isEqualTo(LocalDate.of(2026, 3, 10));
        }

        @Test
        @DisplayName("detecta OFX pelo conteúdo mesmo sem a extensão .ofx")
        void detectsByContent() throws IOException {
            assertThat(reader.read(fixture("itau-conta.ofx"), "download.txt").formato()).startsWith("OFX");
        }
    }

    @Nested
    @DisplayName("CSV")
    class Csv {

        @Test
        @DisplayName("Nubank conta: Data,Valor,Identificador,Descrição com aspas e vírgulas")
        void nubankConta() throws IOException {
            ParsedStatement s = reader.read(fixture("nubank-conta.csv"), "NU_123.csv");

            assertThat(s.pareceCartao()).isFalse();
            assertThat(s.entries()).hasSize(6);
            StatementEntry pix = s.entries().get(0);
            assertThat(pix.data()).isEqualTo(LocalDate.of(2026, 3, 1));
            assertThat(pix.valor()).isEqualByComparingTo("-120.00");
            assertThat(pix.idExterno()).isEqualTo("65e1a1b2-0001-4c1d-9a00-000000000001");
            assertThat(pix.descricao()).startsWith("Transferência enviada pelo Pix - JOÃO DA SILVA");
        }

        @Test
        @DisplayName("Nubank fatura: date,title,amount (compras positivas) é marcada como cartão")
        void nubankFatura() throws IOException {
            ParsedStatement s = reader.read(fixture("nubank-fatura.csv"), "Nubank_2026-03.csv");

            assertThat(s.pareceCartao()).isTrue();
            assertThat(s.entries()).hasSize(5);
            assertThat(s.entries().get(0).valor()).isEqualByComparingTo("152.37");
            assertThat(s.entries().get(0).idExterno()).isNull();
        }

        @Test
        @DisplayName("Mercado Pago: pula o resumo de saldos, separador ; e números 1.234,56")
        void mercadoPago() throws IOException {
            ParsedStatement s = reader.read(fixture("mercadopago.csv"), "account_statement.csv");

            assertThat(s.entries()).hasSize(3);
            assertThat(s.entries().get(0).valor()).isEqualByComparingTo("2500.00");
            assertThat(s.entries().get(2).valor()).isEqualByComparingTo("-1100.00");
            assertThat(s.entries().get(1).descricao()).isEqualTo("Pagamento com QR Pix Padaria Pão Quente");
            assertThat(s.entries().get(1).idExterno()).isEqualTo("84512345679");
            assertThat(s.entries().get(0).data()).isEqualTo(LocalDate.of(2026, 3, 1));
        }

        @Test
        @DisplayName("relatório com crédito e débito em colunas separadas")
        void creditDebitColumns() {
            String csv = "DATE;DESCRIPTION;SOURCE_ID;NET_CREDIT_AMOUNT;NET_DEBIT_AMOUNT\n"
                    + "2026-03-01T10:00:00.000-03:00;payment;111;100,00;0,00\n"
                    + "2026-03-02T10:00:00.000-03:00;payout;112;0,00;40,00\n";
            ParsedStatement s = reader.read(csv.getBytes(StandardCharsets.UTF_8), "released.csv");

            assertThat(s.entries()).extracting(StatementEntry::valor)
                    .usingElementComparator(BigDecimal::compareTo)
                    .containsExactly(new BigDecimal("100.00"), new BigDecimal("-40.00"));
        }

        @Test
        @DisplayName("CSV com BOM do Excel")
        void bom() {
            String csv = "﻿Data;Descrição;Valor\n10/03/2026;Mercado;-12,34\n";
            ParsedStatement s = reader.read(csv.getBytes(StandardCharsets.UTF_8), "x.csv");
            assertThat(s.entries()).hasSize(1);
            assertThat(s.entries().get(0).valor()).isEqualByComparingTo("-12.34");
        }

        @Test
        @DisplayName("CSV sem colunas reconhecíveis dá mensagem clara")
        void unknownColumns() {
            assertThatThrownBy(() -> reader.read("foo,bar\n1,2\n".getBytes(StandardCharsets.UTF_8), "x.csv"))
                    .isInstanceOf(StatementFormatException.class)
                    .hasMessageContaining("colunas");
        }
    }

    @Test
    @DisplayName("planilhas e PDF são recusados com orientação")
    void unsupportedFormats() {
        assertThatThrownBy(() -> reader.read(new byte[]{1, 2, 3}, "extrato.xlsx"))
                .isInstanceOf(StatementFormatException.class)
                .hasMessageContaining("OFX ou CSV");
    }

    @Test
    @DisplayName("arquivo vazio")
    void empty() {
        assertThatThrownBy(() -> reader.read(new byte[0], "x.ofx")).isInstanceOf(StatementFormatException.class);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "-1.234,56 | -1234.56",
            "1234.56   | 1234.56",
            "R$ 50,00  | 50.00",
            "1.234     | 1234",
            "1.234.567 | 1234567",
            "0.5       | 0.5",
            "(10,00)   | -10.00",
            "50,00-    | -50.00",
            "+3,10     | 3.10",
            "-1,234.56 | -1234.56"
    })
    @DisplayName("valores em formato BR e US")
    void amounts(String raw, String expected) {
        assertThat(Amounts.parse(raw)).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "31/12/2026 | 2026-12-31",
            "31-12-2026 | 2026-12-31",
            "1/2/26     | 2026-02-01",
            "2026-12-31 | 2026-12-31",
            "20261231120000[-03:EST] | 2026-12-31",
            "2026-12-31T23:59:00.000-03:00 | 2026-12-31"
    })
    @DisplayName("datas nos formatos dos bancos")
    void dates(String raw, String expected) {
        assertThat(Dates.parse(raw)).isEqualTo(LocalDate.parse(expected));
    }
}

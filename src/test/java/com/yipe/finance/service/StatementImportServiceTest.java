package com.yipe.finance.service;

import com.yipe.finance.entity.*;
import com.yipe.finance.importer.StatementFormatException;
import com.yipe.finance.importer.StatementReader;
import com.yipe.finance.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

import static com.yipe.finance.importer.StatementReaderTest.fixture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import({StatementImportService.class, StatementReader.class, CategorySuggester.class})
class StatementImportServiceTest {

    @Autowired StatementImportService service;
    @Autowired TransactionRepository transactions;
    @Autowired TestEntityManager em;

    @BeforeEach
    void setUp() {
        for (String c : List.of("Alimentação", "Transporte", "Lazer", "Bobeiras")) em.persist(new Category(c));
        em.persist(new Account("Itaú", "Banco"));
        em.persist(new Account("Nubank", "Banco"));
        em.persist(new Account("Mercado Pago", "Banco"));
        em.persist(new Account("VR", "VR"));
        em.persist(new Card("Cartão Itaú", "Itaú", 25, 5));
        em.persist(new Card("Cartão Nubank", "Nubank", 25, 5));
        em.flush();
    }

    private Map<String, StatementImportService.Candidate> byDescription(StatementImportService.Preview p) {
        return p.candidatos().stream().collect(Collectors.toMap(StatementImportService.Candidate::descricao, c -> c));
    }

    private StatementImportService.Result confirmDefaults(StatementImportService.Preview p) {
        Set<Integer> incluir = p.candidatos().stream().filter(StatementImportService.Candidate::incluidaPorPadrao)
                .map(StatementImportService.Candidate::index).collect(Collectors.toSet());
        return service.confirm(p, incluir, Map.of(), Map.of());
    }

    @Test
    @DisplayName("Itaú conta: salário, gasto, pagamento de fatura e aplicação classificados")
    void itauConta_classification() throws IOException {
        var p = service.prepare(fixture("itau-conta.ofx"), "extrato.ofx", "Itaú");
        var c = byDescription(p);

        assertThat(c.get("PAGTO SALARIO EMPRESA").tipo()).isEqualTo(TransactionType.INCOME);
        assertThat(c.get("PIX TRANSF PADARIA SÃO JOÃO").tipo()).isEqualTo(TransactionType.DEBIT);
        assertThat(c.get("PIX TRANSF PADARIA SÃO JOÃO").categoria()).isEqualTo("Alimentação");
        assertThat(c.get("PAG FATURA CARTAO ITAU").tipo()).isEqualTo(TransactionType.INVOICE_PAYMENT);
        assertThat(c.get("APLICACAO CDB DI").tipo()).isEqualTo(TransactionType.INVESTMENT);
        assertThat(c.get("UBER *TRIP HELP.UBER.COM").categoria()).isEqualTo("Transporte");
        assertThat(c.values()).allMatch(x -> x.valor().signum() > 0);
    }

    @Test
    @DisplayName("importar o mesmo OFX duas vezes não duplica (usa o FITID)")
    void sameFileTwice_noDuplicates() throws IOException {
        var first = service.prepare(fixture("itau-conta.ofx"), "extrato.ofx", "Itaú");
        assertThat(confirmDefaults(first).importadas()).isEqualTo(5);

        var second = service.prepare(fixture("itau-conta.ofx"), "extrato.ofx", "Itaú");
        assertThat(second.totalDuplicadas()).isEqualTo(5);
        assertThat(second.totalIncluidas()).isZero();
        assertThat(transactions.count()).isEqualTo(5);
        assertThat(transactions.findAll()).extracting(Transaction::getIdExterno).contains("ITAU0001");
    }

    @Test
    @DisplayName("confirmar a mesma prévia duas vezes (duplo clique) não duplica")
    void confirmTwice_noDuplicates() throws IOException {
        var p = service.prepare(fixture("itau-conta.ofx"), "extrato.ofx", "Itaú");
        confirmDefaults(p);
        confirmDefaults(p);
        assertThat(transactions.count()).isEqualTo(5);
    }

    @Test
    @DisplayName("Itaú cartão (OFX): compras viram CREDIT, pagamento é ignorado, estorno abate e parcela é lida")
    void itauCartao() throws IOException {
        var p = service.prepare(fixture("itau-cartao.ofx"), "fatura.ofx", "Cartão Itaú");
        var c = byDescription(p);

        assertThat(p.cartao()).isTrue();
        assertThat(c.get("IFOOD *RESTAURANTE").tipo()).isEqualTo(TransactionType.CREDIT);
        assertThat(c.get("IFOOD *RESTAURANTE").valor()).isEqualByComparingTo("89.90");
        assertThat(c.get("IFOOD *RESTAURANTE").categoria()).isEqualTo("Alimentação");
        assertThat(c.get("MAGAZINE LUIZA 03/10").parcela()).isEqualTo("3/10");
        assertThat(c.get("PAGAMENTO EFETUADO").tipo()).isNull();
        assertThat(c.get("PAGAMENTO EFETUADO").incluidaPorPadrao()).isFalse();
        assertThat(c.get("ESTORNO NETFLIX").tipo()).isEqualTo(TransactionType.CREDIT);
        assertThat(c.get("ESTORNO NETFLIX").valor()).isEqualByComparingTo("-39.90");

        confirmDefaults(p);
        BigDecimal totalCartao = transactions.findAll().stream().map(Transaction::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalCartao).isEqualByComparingTo("300.00");   // 89,90 + 250,00 − 39,90
    }

    @Test
    @DisplayName("Nubank fatura (CSV com compras positivas): sinal normalizado")
    void nubankFatura() throws IOException {
        var p = service.prepare(fixture("nubank-fatura.csv"), "fatura.csv", "Cartão Nubank");
        var c = byDescription(p);

        assertThat(c.get("Mercado Extra").tipo()).isEqualTo(TransactionType.CREDIT);
        assertThat(c.get("Mercado Extra").valor()).isEqualByComparingTo("152.37");
        assertThat(c.get("Amazon - Parcela 2/6").parcela()).isEqualTo("2/6");
        assertThat(c.get("Pagamento recebido").tipo()).isNull();
        assertThat(c.get("Estorno de Uber *Trip").valor()).isEqualByComparingTo("-23.10");
    }

    @Test
    @DisplayName("Nubank fatura sem ID: reimportar não duplica (data + descrição + valor)")
    void nubankFatura_twice() throws IOException {
        confirmDefaults(service.prepare(fixture("nubank-fatura.csv"), "fatura.csv", "Cartão Nubank"));
        var again = service.prepare(fixture("nubank-fatura.csv"), "fatura.csv", "Cartão Nubank");
        assertThat(again.totalIncluidas()).isZero();
    }

    @Test
    @DisplayName("Nubank conta: Pix vira descrição curta; aplicação, resgate e pagamento de fatura")
    void nubankConta() throws IOException {
        var p = service.prepare(fixture("nubank-conta.csv"), "nu.csv", "Nubank");
        var c = byDescription(p);

        assertThat(c).containsKeys("Pix enviado - JOÃO DA SILVA", "Pix recebido - EMPRESA XYZ LTDA");
        assertThat(c.get("Pix recebido - EMPRESA XYZ LTDA").tipo()).isEqualTo(TransactionType.INCOME);
        assertThat(c.get("Compra no débito - SPOTIFY").categoria()).isEqualTo("Lazer");
        assertThat(c.get("Aplicação RDB").tipo()).isEqualTo(TransactionType.INVESTMENT);
        assertThat(c.get("Resgate RDB").tipo()).isEqualTo(TransactionType.ADJUSTMENT_INCOME);
        assertThat(c.get("Pagamento de fatura").tipo()).isEqualTo(TransactionType.INVOICE_PAYMENT);
    }

    @Test
    @DisplayName("Mercado Pago CSV")
    void mercadoPago() throws IOException {
        var p = service.prepare(fixture("mercadopago.csv"), "mp.csv", "Mercado Pago");
        var c = byDescription(p);

        assertThat(c.get("Pix recebido Fulano de Tal").tipo()).isEqualTo(TransactionType.INCOME);
        assertThat(c.get("Pagamento Mercado Livre").tipo()).isEqualTo(TransactionType.DEBIT);
        assertThat(c.get("Pagamento Mercado Livre").valor()).isEqualByComparingTo("1100.00");
        assertThat(c.get("Pagamento Mercado Livre").categoria()).isEqualTo("Bobeiras");   // compras, não supermercado
    }

    @Test
    @DisplayName("conta do tipo VR gera lançamentos VR")
    void vrAccount() {
        String csv = "Data;Descrição;Valor\n10/03/2026;Restaurante Bom Prato;-32,00\n";
        var p = service.prepare(csv.getBytes(), "vr.csv", "VR");
        assertThat(p.candidatos().get(0).tipo()).isEqualTo(TransactionType.VR);
    }

    @Test
    @DisplayName("aprende com o histórico: categoria corrigida vale para o mesmo Pix na próxima importação")
    void learnsFromHistory() throws IOException {
        var first = service.prepare(fixture("nubank-conta.csv"), "nu.csv", "Nubank");
        var pix = byDescription(first).get("Pix enviado - JOÃO DA SILVA");
        assertThat(pix.categoria()).isNull();

        // Na prévia, o usuário escolhe "Bobeiras" para o Pix do João
        Set<Integer> all = first.candidatos().stream().filter(StatementImportService.Candidate::incluidaPorPadrao)
                .map(StatementImportService.Candidate::index).collect(Collectors.toSet());
        service.confirm(first, all, Map.of(), Map.of(pix.index(), "Bobeiras"));

        String next = "Data,Valor,Identificador,Descrição\n"
                + "01/04/2026,-80.00,novo-id,\"Transferência enviada pelo Pix - JOÃO DA SILVA - •••.123.456-•• - NU PAGAMENTOS\"\n";
        var second = service.prepare(next.getBytes(), "nu.csv", "Nubank");
        assertThat(second.candidatos().get(0).categoria()).isEqualTo("Bobeiras");
    }

    @Test
    @DisplayName("ajustes da prévia: trocar tipo, desmarcar e 'não importar'")
    void confirmWithOverrides() throws IOException {
        var p = service.prepare(fixture("itau-conta.ofx"), "extrato.ofx", "Itaú");
        var c = byDescription(p);
        int salario = c.get("PAGTO SALARIO EMPRESA").index();
        int uber = c.get("UBER *TRIP HELP.UBER.COM").index();
        int padaria = c.get("PIX TRANSF PADARIA SÃO JOÃO").index();

        Map<Integer, TransactionType> tipos = new HashMap<>();
        tipos.put(uber, TransactionType.ADJUSTMENT_EXPENSE);
        tipos.put(padaria, null);                       // "Não importar"
        var result = service.confirm(p, Set.of(salario, uber, padaria), tipos, Map.of(uber, ""));

        assertThat(result.importadas()).isEqualTo(2);
        Transaction uberTx = transactions.findAll().stream()
                .filter(t -> t.getDescricao().startsWith("UBER")).findFirst().orElseThrow();
        assertThat(uberTx.getTipo()).isEqualTo(TransactionType.ADJUSTMENT_EXPENSE);
        assertThat(uberTx.getCategoria()).isNull();
        assertThat(uberTx.getConta()).isEqualTo("Itaú");
    }

    @Test
    @DisplayName("conta inexistente é recusada")
    void unknownAccount() {
        assertThatThrownBy(() -> service.prepare("x".getBytes(), "x.csv", "Banco Fantasma"))
                .isInstanceOf(StatementFormatException.class);
    }

    @Test
    @DisplayName("limpeza de descrição e parcelas")
    void helpers() {
        assertThat(StatementImportService.cleanDescription("  Compra   no débito  ")).isEqualTo("Compra no débito");
        assertThat(StatementImportService.installment("Loja - Parcela 3/12", false)).isEqualTo("3/12");
        assertThat(StatementImportService.installment("LOJA 03/10", true)).isEqualTo("3/10");
        assertThat(StatementImportService.installment("LOJA 03/10", false)).isEqualTo("Única");
        assertThat(StatementImportService.installment("LOJA 12/03", true)).isEqualTo("Única"); // parece data
        assertThat(CategorySuggester.merchantKey("Pix enviado - JOÃO DA SILVA")).isEqualTo("joao da silva");
    }
}

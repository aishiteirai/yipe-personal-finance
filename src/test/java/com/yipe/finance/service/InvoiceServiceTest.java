package com.yipe.finance.service;

import com.yipe.finance.entity.Card;
import com.yipe.finance.entity.Transaction;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.TransactionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @Mock
    TransactionRepository transactionRepository;
    @Mock
    CardRepository cardRepository;

    @InjectMocks
    InvoiceService service;

    Card card = new Card("Nubank", "Nubank", 25, 5);

    // Cartão "Nubank": fecha dia 25, vence dia 5 -> fatura vence no mês seguinte ao fechamento.

    @Test
    @DisplayName("compra antes do fechamento cai na fatura que vence no mês seguinte")
    void period_beforeClosing_isDueNextMonth() {
        // 10/06 -> fecha 25/06 -> vence 05/07
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 6, 10), card)).isEqualTo("2026-07");
    }

    @Test
    @DisplayName("compra no dia do fechamento vai para a fatura seguinte")
    void period_onClosingDay_goesToNextInvoice() {
        // 25/06 -> fecha 25/07 -> vence 05/08
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 6, 25), card)).isEqualTo("2026-08");
    }

    @Test
    @DisplayName("compra depois do fechamento vai para a fatura seguinte")
    void period_afterClosing_goesToNextInvoice() {
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 6, 28), card)).isEqualTo("2026-08");
    }

    @Test
    @DisplayName("virada de ano")
    void period_rollsYear() {
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 12, 10), card)).isEqualTo("2027-01");
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 12, 28), card)).isEqualTo("2027-02");
    }

    @Test
    @DisplayName("vencimento depois do fechamento no mesmo mês (fecha 3, vence 10)")
    void period_dueSameMonthAsClosing() {
        Card c = new Card("Itaú", "Itaú", 3, 10);
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 3, 2), c)).isEqualTo("2026-03");
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 3, 3), c)).isEqualTo("2026-04");
        assertThat(service.dueDateOf(YearMonth.of(2026, 4), c)).isEqualTo(LocalDate.of(2026, 4, 10));
        assertThat(service.closingDateOf(YearMonth.of(2026, 4), c)).isEqualTo(LocalDate.of(2026, 4, 3));
    }

    @Test
    @DisplayName("fechamento dia 31 usa o último dia em meses curtos")
    void period_closingDay31_inFebruary() {
        Card c = new Card("MP", "Mercado Pago", 31, 10);
        // fecha 28/02 -> compra no dia 28 já vai para a próxima (fecha 31/03, vence 10/04)
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 2, 27), c)).isEqualTo("2026-03");
        assertThat(service.calculateInvoicePeriod(LocalDate.of(2026, 2, 28), c)).isEqualTo("2026-04");
        assertThat(service.closingDateOf(YearMonth.of(2026, 3), c)).isEqualTo(LocalDate.of(2026, 2, 28));
    }

    @Test
    @DisplayName("vencimento dia 31 em mês curto vira o último dia do mês")
    void dueDate_clampedToMonthLength() {
        Card c = new Card("X", "X", 20, 31);
        assertThat(service.dueDateOf(YearMonth.of(2026, 2), c)).isEqualTo(LocalDate.of(2026, 2, 28));
    }

    @Test
    @DisplayName("should return cards with credit transactions")
    void getCardsWithTransactions_shouldFilterByCreditUsage() {
        when(cardRepository.findAll()).thenReturn(List.of(
                new Card("Nubank", "Nubank", 25, 5),
                new Card("Itaú", "Itaú", 15, 10)
        ));
        Transaction t = new Transaction();
        t.setTipo(TransactionType.CREDIT);
        t.setConta("Nubank");
        when(transactionRepository.findByTipoIn(List.of(TransactionType.CREDIT)))
                .thenReturn(List.of(t));

        List<Card> result = service.getCardsWithTransactions();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getNome()).isEqualTo("Nubank");
    }

    @Test
    @DisplayName("fatura soma só as compras do ciclo e traz fechamento/vencimento corretos")
    void getInvoice_sumsCycleAndHasDates() {
        when(cardRepository.findById("Nubank")).thenReturn(Optional.of(card));
        when(transactionRepository.findByContaAndTipo("Nubank", TransactionType.CREDIT))
                .thenReturn(List.of(credit(2026, 6, 10, 100), credit(2026, 6, 28, 200)));
        when(transactionRepository.findByTipoAndDescricao(eq(TransactionType.INVOICE_PAYMENT), anyString()))
                .thenReturn(List.of());

        InvoiceService.InvoiceData invoice = service.getInvoice("Nubank", "2026-07");

        assertThat(invoice.getTotal()).isEqualByComparingTo("100");
        assertThat(invoice.getTransactions()).hasSize(1);
        assertThat(invoice.getFechamento()).isEqualTo(LocalDate.of(2026, 6, 25));
        assertThat(invoice.getVencimento()).isEqualTo(LocalDate.of(2026, 7, 5));
        assertThat(invoice.getNomeMes()).isEqualTo("Julho");
        // Regressão: a compra de 10/06 nunca pode "vencer" antes dela mesma.
        assertThat(invoice.getVencimento()).isAfter(LocalDate.of(2026, 6, 10));
    }

    @Test
    @DisplayName("status da fatura: aberta, fechada, atrasada e paga")
    void invoiceStatus() {
        when(cardRepository.findById("Nubank")).thenReturn(Optional.of(card));
        when(transactionRepository.findByContaAndTipo("Nubank", TransactionType.CREDIT))
                .thenReturn(List.of(credit(2026, 6, 10, 100)));
        when(transactionRepository.findByTipoAndDescricao(eq(TransactionType.INVOICE_PAYMENT), anyString()))
                .thenReturn(List.of());

        InvoiceService.InvoiceData invoice = service.getInvoice("Nubank", "2026-07");
        assertThat(invoice.statusOn(LocalDate.of(2026, 6, 20))).isEqualTo("Aberta");
        assertThat(invoice.statusOn(LocalDate.of(2026, 6, 25))).isEqualTo("Fechada");
        assertThat(invoice.statusOn(LocalDate.of(2026, 7, 6))).isEqualTo("Atrasada");

        Transaction payment = new Transaction();
        payment.setValor(BigDecimal.valueOf(100));
        when(transactionRepository.findByTipoAndDescricao(TransactionType.INVOICE_PAYMENT,
                InvoiceService.paymentDescription("Nubank", YearMonth.of(2026, 7))))
                .thenReturn(List.of(payment));
        InvoiceService.InvoiceData paid = service.getInvoice("Nubank", "2026-07");
        assertThat(paid.statusOn(LocalDate.of(2026, 7, 6))).isEqualTo("Paga");
        assertThat(paid.getRestante()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("pagar fatura cria lançamento INVOICE_PAYMENT saindo da conta")
    void pay_createsInvoicePayment() {
        when(cardRepository.findById("Nubank")).thenReturn(Optional.of(card));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        Transaction t = service.pay("Nubank", "2026-07", "Itaú", LocalDate.of(2026, 7, 5), BigDecimal.valueOf(100));

        assertThat(t.getTipo()).isEqualTo(TransactionType.INVOICE_PAYMENT);
        assertThat(t.getConta()).isEqualTo("Itaú");
        assertThat(t.getValor()).isEqualByComparingTo("100");
        assertThat(t.getDescricao()).isEqualTo("Pagamento fatura Nubank 07/2026");
        assertThat(t.getCategoria()).isNull();
    }

    @Test
    @DisplayName("pagar fatura com valor não positivo é rejeitado")
    void pay_rejectsNonPositive() {
        when(cardRepository.findById("Nubank")).thenReturn(Optional.of(card));
        assertThatThrownBy(() -> service.pay("Nubank", "2026-07", "Itaú", LocalDate.now(), BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Transaction credit(int y, int m, int d, int valor) {
        Transaction t = new Transaction();
        t.setData(LocalDate.of(y, m, d));
        t.setValor(BigDecimal.valueOf(valor));
        t.setTipo(TransactionType.CREDIT);
        t.setConta("Nubank");
        return t;
    }
}

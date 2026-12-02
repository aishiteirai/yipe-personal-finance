package com.yipe.finance.service;

import com.yipe.finance.entity.Card;
import com.yipe.finance.entity.Transaction;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.exception.ResourceNotFoundException;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Faturas de cartão.
 *
 * <p>Uma fatura é identificada pelo <b>mês de vencimento</b> ("2026-04" = fatura que vence em abril),
 * como nos apps do Nubank e do Itaú. Compras feitas no dia do fechamento ou depois entram na fatura seguinte.
 */
@Service
public class InvoiceService {

    private final TransactionRepository transactionRepository;
    private final CardRepository cardRepository;

    public InvoiceService(TransactionRepository transactionRepository, CardRepository cardRepository) {
        this.transactionRepository = transactionRepository;
        this.cardRepository = cardRepository;
    }

    /** Referência (yyyy-MM do vencimento) da fatura em que uma compra feita em {@code purchaseDate} cai. */
    public String calculateInvoicePeriod(LocalDate purchaseDate, Card card) {
        YearMonth purchaseMonth = YearMonth.from(purchaseDate);
        YearMonth closingMonth = purchaseDate.isBefore(closingDate(purchaseMonth, card))
                ? purchaseMonth
                : purchaseMonth.plusMonths(1);
        return dueMonthForClosing(closingMonth, card).toString();
    }

    /** Data de fechamento da fatura que vence em {@code dueMonth}. */
    public LocalDate closingDateOf(YearMonth dueMonth, Card card) {
        YearMonth closingMonth = dueAfterClosingInNextMonth(card) ? dueMonth.minusMonths(1) : dueMonth;
        return closingDate(closingMonth, card);
    }

    /** Data de vencimento da fatura que vence em {@code dueMonth}. */
    public LocalDate dueDateOf(YearMonth dueMonth, Card card) {
        return dueMonth.atDay(Math.min(card.getDiaVencimento(), dueMonth.lengthOfMonth()));
    }

    public List<Card> getCardsWithTransactions() {
        List<Card> allCards = cardRepository.findAll();
        List<Transaction> creditTxns = transactionRepository.findByTipoIn(
                List.of(TransactionType.CREDIT));

        if (creditTxns.isEmpty()) return allCards;

        Set<String> cardNames = creditTxns.stream()
                .map(Transaction::getConta)
                .collect(Collectors.toSet());

        return allCards.stream()
                .filter(c -> cardNames.contains(c.getNome()))
                .collect(Collectors.toList());
    }

    /** Fatura aberta hoje (a que recebe as compras feitas agora). */
    public String currentPeriod(String cardName) {
        return cardRepository.findById(cardName)
                .map(card -> calculateInvoicePeriod(LocalDate.now(), card))
                .orElse(YearMonth.now().toString());
    }

    public List<String> getInvoicePeriods(String cardName) {
        Card card = cardRepository.findById(cardName).orElse(null);
        if (card == null) return List.of();

        List<Transaction> creditTxns = transactionRepository
                .findByContaAndTipo(cardName, TransactionType.CREDIT);

        Set<String> periods = creditTxns.stream()
                .map(t -> calculateInvoicePeriod(t.getData(), card))
                .collect(Collectors.toCollection(TreeSet::new));

        periods.add(calculateInvoicePeriod(LocalDate.now(), card));

        return new ArrayList<>(periods).reversed();
    }

    public InvoiceData getInvoice(String cardName, String mesAno) {
        Card card = cardRepository.findById(cardName).orElse(null);
        if (card == null) return null;

        List<Transaction> allCredit = transactionRepository
                .findByContaAndTipo(cardName, TransactionType.CREDIT);

        List<Transaction> invoiceTxns = allCredit.stream()
                .filter(t -> calculateInvoicePeriod(t.getData(), card).equals(mesAno))
                .sorted((a, b) -> b.getData().compareTo(a.getData()))
                .collect(Collectors.toList());

        BigDecimal total = invoiceTxns.stream()
                .map(Transaction::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        YearMonth dueMonth = YearMonth.parse(mesAno);
        BigDecimal paid = transactionRepository
                .findByTipoAndDescricao(TransactionType.INVOICE_PAYMENT, paymentDescription(cardName, dueMonth))
                .stream()
                .map(Transaction::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new InvoiceData(cardName, mesAno, total, paid,
                closingDateOf(dueMonth, card), dueDateOf(dueMonth, card),
                MESES_PT[dueMonth.getMonthValue() - 1], dueMonth.getYear(), invoiceTxns);
    }

    /**
     * Faturas com valor a pagar e vencimento a partir de {@code from} (inclui atrasadas recentes),
     * de todos os cartões, da que vence primeiro para a última.
     */
    public List<InvoiceData> upcoming(LocalDate from) {
        List<InvoiceData> result = new ArrayList<>();
        for (Card card : cardRepository.findAll()) {
            for (String period : getInvoicePeriods(card.getNome())) {
                if (dueDateOf(YearMonth.parse(period), card).isBefore(from)) continue;
                InvoiceData invoice = getInvoice(card.getNome(), period);
                if (invoice.getRestante().signum() > 0) result.add(invoice);
            }
        }
        result.sort(Comparator.comparing(InvoiceData::getVencimento).thenComparing(InvoiceData::getCartaoNome));
        return result;
    }

    /**
     * Registra o pagamento da fatura: um lançamento {@link TransactionType#INVOICE_PAYMENT} saindo da conta
     * bancária. É ele que desconta o cartão do saldo geral (as compras CREDIT não mexem no saldo).
     */
    @Transactional
    public Transaction pay(String cardName, String mesAno, String conta, LocalDate data, BigDecimal valor) {
        if (cardRepository.findById(cardName).isEmpty()) {
            throw new ResourceNotFoundException("Cartão", cardName);
        }
        if (valor == null || valor.signum() <= 0) {
            throw new IllegalArgumentException("Valor do pagamento deve ser positivo.");
        }
        Transaction t = new Transaction();
        t.setTipo(TransactionType.INVOICE_PAYMENT);
        t.setData(data);
        t.setValor(valor);
        t.setConta(conta);
        t.setCategoria(null);
        t.setDescricao(paymentDescription(cardName, YearMonth.parse(mesAno)));
        t.setParcela("Única");
        return transactionRepository.save(t);
    }

    public static String paymentDescription(String cardName, YearMonth dueMonth) {
        return String.format("Pagamento fatura %s %02d/%d", cardName, dueMonth.getMonthValue(), dueMonth.getYear());
    }

    private static LocalDate closingDate(YearMonth month, Card card) {
        return month.atDay(Math.min(card.getDiaFechamento(), month.lengthOfMonth()));
    }

    /** Se o vencimento é no mesmo dia ou antes do fechamento (ex.: fecha 25, vence 5), ele cai no mês seguinte. */
    private static boolean dueAfterClosingInNextMonth(Card card) {
        return card.getDiaVencimento() <= card.getDiaFechamento();
    }

    private static YearMonth dueMonthForClosing(YearMonth closingMonth, Card card) {
        return dueAfterClosingInNextMonth(card) ? closingMonth.plusMonths(1) : closingMonth;
    }

    private static final String[] MESES_PT = {
            "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
            "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"
    };

    public static class InvoiceData {
        private final String cartaoNome;
        private final String mesAno;
        private final BigDecimal total;
        private final BigDecimal pago;
        private final LocalDate fechamento;
        private final LocalDate vencimento;
        private final String nomeMes;
        private final int ano;
        private final List<Transaction> transactions;

        public InvoiceData(String cartaoNome, String mesAno, BigDecimal total, BigDecimal pago,
                           LocalDate fechamento, LocalDate vencimento, String nomeMes, int ano,
                           List<Transaction> transactions) {
            this.cartaoNome = cartaoNome;
            this.mesAno = mesAno;
            this.total = total;
            this.pago = pago;
            this.fechamento = fechamento;
            this.vencimento = vencimento;
            this.nomeMes = nomeMes;
            this.ano = ano;
            this.transactions = transactions;
        }

        public String getCartaoNome() { return cartaoNome; }
        public String getMesAno() { return mesAno; }
        public BigDecimal getTotal() { return total; }
        public BigDecimal getPago() { return pago; }
        public BigDecimal getRestante() { return total.subtract(pago).max(BigDecimal.ZERO); }
        public LocalDate getFechamento() { return fechamento; }
        public LocalDate getVencimento() { return vencimento; }
        public int getDiaVencimento() { return vencimento.getDayOfMonth(); }
        public String getNomeMes() { return nomeMes; }
        public int getAno() { return ano; }
        public List<Transaction> getTransactions() { return transactions; }

        public String getStatus() { return statusOn(LocalDate.now()); }

        /** "Paga", "Atrasada", "Fechada" ou "Aberta" na data informada. */
        public String statusOn(LocalDate today) {
            if (total.signum() > 0 && pago.compareTo(total) >= 0) return "Paga";
            if (!today.isBefore(fechamento)) {
                return today.isAfter(vencimento) && total.signum() > 0 ? "Atrasada" : "Fechada";
            }
            return "Aberta";
        }
    }
}

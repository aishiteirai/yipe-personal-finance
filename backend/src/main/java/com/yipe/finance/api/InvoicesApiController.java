package com.yipe.finance.api;

import com.yipe.finance.api.dto.InvoiceDtos.*;
import com.yipe.finance.exception.ResourceNotFoundException;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.service.InvoiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** Faturas de cartão. O período é o mês de VENCIMENTO (yyyy-MM). */
@RestController
@RequestMapping("/api/v1/cards/{card}/invoices")
@Tag(name = "Faturas")
public class InvoicesApiController {

    private final InvoiceService invoices;
    private final CardRepository cards;

    public InvoicesApiController(InvoiceService invoices, CardRepository cards) {
        this.invoices = invoices;
        this.cards = cards;
    }

    @Operation(summary = "Faturas existentes do cartão (mais recentes primeiro) e a fatura aberta hoje")
    @GetMapping
    public InvoicePeriods periods(@PathVariable String card) {
        requireCard(card);
        return new InvoicePeriods(card, invoices.currentPeriod(card), invoices.getInvoicePeriods(card));
    }

    @Operation(summary = "Detalhe da fatura: total, pago, fechamento, vencimento, status e compras")
    @GetMapping("/{period}")
    public InvoiceView invoice(@PathVariable String card, @PathVariable String period) {
        requireCard(card);
        return InvoiceView.of(invoices.getInvoice(card, validPeriod(period)));
    }

    @Operation(summary = "Registra o pagamento da fatura (sai da conta informada e desconta do saldo)")
    @PostMapping("/{period}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceView pay(@PathVariable String card, @PathVariable String period,
                           @Valid @RequestBody PaymentRequest body) {
        requireCard(card);
        String p = validPeriod(period);
        invoices.pay(card, p, body.account(), body.date(), body.amount());
        return InvoiceView.of(invoices.getInvoice(card, p));
    }

    private void requireCard(String card) {
        if (!cards.existsById(card)) throw new ResourceNotFoundException("Cartão", card);
    }

    private static String validPeriod(String period) {
        try {
            return YearMonth.parse(period).toString();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Período deve estar no formato yyyy-MM.");
        }
    }
}

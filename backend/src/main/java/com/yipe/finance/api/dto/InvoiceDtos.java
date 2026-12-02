package com.yipe.finance.api.dto;

import com.yipe.finance.api.dto.TransactionDtos.TransactionView;
import com.yipe.finance.service.InvoiceService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class InvoiceDtos {
    private InvoiceDtos() {}

    /** @param current fatura que está recebendo as compras de hoje (yyyy-MM do vencimento) */
    public record InvoicePeriods(String card, String current, List<String> periods) {}

    /**
     * @param period  yyyy-MM do <b>vencimento</b>
     * @param status  Aberta, Fechada, Atrasada ou Paga
     */
    public record InvoiceView(String card, String period, String label, @Money BigDecimal total,
                              @Money BigDecimal paid, @Money BigDecimal remaining, LocalDate closingDate,
                              LocalDate dueDate, String status, List<TransactionView> transactions) {
        public static InvoiceView of(InvoiceService.InvoiceData i) {
            return new InvoiceView(i.getCartaoNome(), i.getMesAno(), i.getNomeMes() + "/" + i.getAno(),
                    i.getTotal(), i.getPago(), i.getRestante(), i.getFechamento(), i.getVencimento(),
                    i.getStatus(), i.getTransactions().stream().map(TransactionView::of).toList());
        }
    }

    public record PaymentRequest(@NotBlank String account, @NotNull LocalDate date,
                                 @NotNull @Positive @Money BigDecimal amount) {}

    /** Fatura a pagar (resumo, sem as compras). */
    public record UpcomingInvoice(String card, String period, String label, LocalDate dueDate,
                                  @Money BigDecimal total, @Money BigDecimal remaining, String status) {
        public static UpcomingInvoice of(InvoiceService.InvoiceData i) {
            return new UpcomingInvoice(i.getCartaoNome(), i.getMesAno(), i.getNomeMes() + "/" + i.getAno(),
                    i.getVencimento(), i.getTotal(), i.getRestante(), i.getStatus());
        }
    }
}

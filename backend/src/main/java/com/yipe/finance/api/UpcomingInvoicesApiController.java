package com.yipe.finance.api;

import com.yipe.finance.api.dto.InvoiceDtos.UpcomingInvoice;
import com.yipe.finance.service.InvoiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/invoices")
@Tag(name = "Faturas")
public class UpcomingInvoicesApiController {

    private final InvoiceService invoices;

    public UpcomingInvoicesApiController(InvoiceService invoices) {
        this.invoices = invoices;
    }

    @Operation(summary = "Faturas a pagar de todos os cartões (inclui atrasadas dos últimos dias), "
            + "da que vence primeiro. Usado no Início e nos avisos de vencimento do app.")
    @GetMapping("/upcoming")
    public List<UpcomingInvoice> upcoming(@RequestParam(defaultValue = "30") int overdueDays) {
        if (overdueDays < 0 || overdueDays > 365) throw new IllegalArgumentException("overdueDays entre 0 e 365.");
        return invoices.upcoming(LocalDate.now().minusDays(overdueDays)).stream().map(UpcomingInvoice::of).toList();
    }
}

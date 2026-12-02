package com.yipe.finance.controller;

import com.yipe.finance.repository.AccountRepository;
import com.yipe.finance.service.InvoiceService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
@RequestMapping("/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final AccountRepository accountRepository;

    public InvoiceController(InvoiceService invoiceService, AccountRepository accountRepository) {
        this.invoiceService = invoiceService;
        this.accountRepository = accountRepository;
    }

    @GetMapping
    public String invoices(@RequestParam(required = false) String cartao,
                           @RequestParam(required = false) String mesAno,
                           Model model) {
        model.addAttribute("activePage", "invoices");

        var cards = invoiceService.getCardsWithTransactions();
        model.addAttribute("cartoes", cards);
        model.addAttribute("noData", cards.isEmpty());

        if (cards.isEmpty()) {
            return "invoices";
        }

        String selectedCard = (cartao != null && !cartao.isBlank()) ? cartao : cards.get(0).getNome();
        model.addAttribute("selectedCard", selectedCard);

        var periods = invoiceService.getInvoicePeriods(selectedCard);
        model.addAttribute("periods", periods);

        // Sem período escolhido, abre a fatura que está recebendo as compras de hoje.
        String selectedPeriod = (mesAno != null && !mesAno.isBlank()) ? mesAno
                : invoiceService.currentPeriod(selectedCard);
        if ((selectedPeriod == null || !periods.contains(selectedPeriod)) && !periods.isEmpty()) {
            selectedPeriod = periods.get(0);
        }
        model.addAttribute("selectedPeriod", selectedPeriod);

        var invoice = invoiceService.getInvoice(selectedCard, selectedPeriod);
        model.addAttribute("invoice", invoice);
        model.addAttribute("contas", accountRepository.findAll());
        model.addAttribute("hoje", LocalDate.now());

        return "invoices";
    }

    @PostMapping("/pay")
    public String pay(@RequestParam String cartao,
                      @RequestParam String mesAno,
                      @RequestParam String conta,
                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                      @RequestParam BigDecimal valor,
                      RedirectAttributes redirect) {
        invoiceService.pay(cartao, mesAno, conta, data, valor);
        redirect.addFlashAttribute("success", "Pagamento da fatura registrado!");
        return "redirect:" + UriComponentsBuilder.fromPath("/invoices")
                .queryParam("cartao", cartao)
                .queryParam("mesAno", mesAno)
                .encode().toUriString();
    }
}

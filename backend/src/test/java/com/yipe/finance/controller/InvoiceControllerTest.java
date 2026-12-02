package com.yipe.finance.controller;

import com.yipe.finance.repository.AccountRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import com.yipe.finance.entity.Card;
import com.yipe.finance.service.InvoiceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InvoiceController.class)
@WithMockUser
class InvoiceControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    InvoiceService invoiceService;

    @MockitoBean
    AccountRepository accountRepository;

    @Test
    @DisplayName("GET /invoices with no cards should show empty state")
    void invoices_withNoCards_shouldShowEmptyState() throws Exception {
        when(invoiceService.getCardsWithTransactions()).thenReturn(List.of());

        mockMvc.perform(get("/invoices"))
                .andExpect(status().isOk())
                .andExpect(view().name("invoices"))
                .andExpect(model().attributeExists("activePage"))
                .andExpect(model().attribute("noData", true));
    }

    @Test
    @DisplayName("GET /invoices with cards should render invoices")
    void invoices_withCards_shouldRenderInvoices() throws Exception {
        var card = new Card("Nubank", "Nubank", 5, 10);
        when(invoiceService.getCardsWithTransactions()).thenReturn(List.of(card));
        when(invoiceService.getInvoicePeriods("Nubank")).thenReturn(List.of("2026-06"));
        when(invoiceService.getInvoice("Nubank", "2026-06"))
                .thenReturn(invoice("Nubank", "2026-06", 1500));

        mockMvc.perform(get("/invoices"))
                .andExpect(status().isOk())
                .andExpect(view().name("invoices"))
                .andExpect(model().attribute("noData", false))
                .andExpect(model().attribute("selectedCard", "Nubank"))
                .andExpect(model().attribute("selectedPeriod", "2026-06"))
                .andExpect(model().attributeExists("invoice"));
    }

    @Test
    @DisplayName("GET /invoices with specific card and period should use provided params")
    void invoices_withParams_shouldUseProvidedValues() throws Exception {
        var card = new Card("Nubank", "Nubank", 5, 10);
        var card2 = new Card("Inter", "Inter", 10, 15);
        when(invoiceService.getCardsWithTransactions()).thenReturn(List.of(card, card2));
        when(invoiceService.getInvoicePeriods("Inter")).thenReturn(List.of("2026-07", "2026-06"));
        when(invoiceService.getInvoice("Inter", "2026-07"))
                .thenReturn(invoice("Inter", "2026-07", 800));

        mockMvc.perform(get("/invoices")
                        .param("cartao", "Inter")
                        .param("mesAno", "2026-07"))
                .andExpect(status().isOk())
                .andExpect(view().name("invoices"))
                .andExpect(model().attribute("selectedCard", "Inter"))
                .andExpect(model().attribute("selectedPeriod", "2026-07"))
                .andExpect(model().attributeExists("invoice"));
    }

    @Test
    @DisplayName("GET /invoices with invalid period should fall back to first available")
    void invoices_withInvalidPeriod_shouldFallback() throws Exception {
        var card = new Card("Nubank", "Nubank", 5, 10);
        when(invoiceService.getCardsWithTransactions()).thenReturn(List.of(card));
        when(invoiceService.getInvoicePeriods("Nubank")).thenReturn(List.of("2026-06", "2026-05"));
        when(invoiceService.getInvoice("Nubank", "2026-06"))
                .thenReturn(invoice("Nubank", "2026-06", 1500));

        mockMvc.perform(get("/invoices")
                        .param("mesAno", "2099-01"))
                .andExpect(status().isOk())
                .andExpect(view().name("invoices"))
                .andExpect(model().attribute("selectedPeriod", "2026-06"))
                .andExpect(model().attributeExists("invoice"));
    }

    @Test
    @DisplayName("GET /invoices sem período abre a fatura atual do cartão")
    void invoices_withoutPeriod_opensCurrentInvoice() throws Exception {
        var card = new Card("Nubank", "Nubank", 25, 5);
        when(invoiceService.getCardsWithTransactions()).thenReturn(List.of(card));
        when(invoiceService.getInvoicePeriods("Nubank")).thenReturn(List.of("2026-08", "2026-07", "2026-06"));
        when(invoiceService.currentPeriod("Nubank")).thenReturn("2026-07");
        when(invoiceService.getInvoice("Nubank", "2026-07")).thenReturn(invoice("Nubank", "2026-07", 300));

        mockMvc.perform(get("/invoices"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("selectedPeriod", "2026-07"));
    }

    @Test
    @DisplayName("POST /invoices/pay registra o pagamento e volta para a fatura")
    void pay_shouldRegisterPaymentAndRedirect() throws Exception {
        mockMvc.perform(post("/invoices/pay")
                        .param("cartao", "Cartão Nubank")
                        .param("mesAno", "2026-07")
                        .param("conta", "Itaú")
                        .param("data", "2026-07-05")
                        .param("valor", "300.50")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/invoices?cartao=Cart%C3%A3o%20Nubank&mesAno=2026-07"))
                .andExpect(flash().attributeExists("success"));

        verify(invoiceService).pay("Cartão Nubank", "2026-07", "Itaú",
                LocalDate.of(2026, 7, 5), new BigDecimal("300.50"));
    }

    @Test
    @DisplayName("página inexistente responde 404 (antes respondia 200)")
    void unknownPage_shouldReturn404() throws Exception {
        mockMvc.perform(get("/nao-existe"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error"));
    }

    private static InvoiceService.InvoiceData invoice(String card, String mesAno, int total) {
        YearMonth due = YearMonth.parse(mesAno);
        return new InvoiceService.InvoiceData(card, mesAno, BigDecimal.valueOf(total), BigDecimal.ZERO,
                due.minusMonths(1).atDay(25), due.atDay(5), "Mês", due.getYear(), List.of());
    }
}

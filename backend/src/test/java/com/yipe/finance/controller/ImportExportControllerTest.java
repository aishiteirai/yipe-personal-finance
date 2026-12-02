package com.yipe.finance.controller;

import com.yipe.finance.repository.TransactionRepository;
import com.yipe.finance.service.ImportExportService;
import com.yipe.finance.service.StatementImportService;
import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.importer.StatementFormatException;
import com.yipe.finance.repository.AccountRepository;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.CategoryRepository;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ImportExportController.class)
@WithMockUser
class ImportExportControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TransactionRepository transactionRepository;

    @MockitoBean
    ImportExportService importExportService;

    @MockitoBean
    StatementImportService statementImportService;

    @MockitoBean
    AccountRepository accountRepository;

    @MockitoBean
    CardRepository cardRepository;

    @MockitoBean
    CategoryRepository categoryRepository;

    @Test
    @DisplayName("GET /import-export should return import-export view")
    void page_shouldReturnView() throws Exception {
        when(transactionRepository.count()).thenReturn(90L);

        mockMvc.perform(get("/import-export"))
                .andExpect(status().isOk())
                .andExpect(view().name("import-export"))
                .andExpect(model().attributeExists("activePage"))
                .andExpect(model().attribute("totalTransactions", 90L))
                .andExpect(model().attribute("hasPreview", false));
    }

    @Test
    @DisplayName("GET /import-export/export should return CSV file")
    void export_shouldReturnCsv() throws Exception {
        String csv = "data,descricao,valor,tipo,categoria,conta,parcela\n";
        when(importExportService.exportCsv()).thenReturn(csv);

        mockMvc.perform(get("/import-export/export"))
                .andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.CONTENT_DISPOSITION))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.containsString("backup_")))
                .andExpect(content().contentType("text/csv; charset=UTF-8"));
    }

    @Test
    @DisplayName("POST /import-export/import/preview with valid file should show preview")
    void preview_withValidFile_shouldShowPreview() throws Exception {
        String csvContent = "data,descricao,valor,tipo,categoria,conta,parcela\n"
                + "2026-01-01,Test,100.00,DEBIT,Food,NuConta,Única\n"
                + "2026-01-02,Test2,200.00,CREDIT,Transporte,NuConta,Única";
        MockMultipartFile file = new MockMultipartFile("file", "test.csv",
                "text/csv", csvContent.getBytes());

        var parsed = List.of(
                new String[]{"2026-01-01", "Test", "100.00", "DEBIT", "Food", "NuConta", "Única"},
                new String[]{"2026-01-02", "Test2", "200.00", "CREDIT", "Transporte", "NuConta", "Única"}
        );
        when(importExportService.parseRows(any())).thenReturn(parsed);
        when(importExportService.parsePreview(parsed)).thenReturn(parsed);
        when(transactionRepository.count()).thenReturn(90L);

        mockMvc.perform(multipart("/import-export/import/preview")
                        .file(file)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("import-export"))
                .andExpect(model().attribute("hasPreview", true))
                .andExpect(model().attributeExists("previewRows"))
                .andExpect(model().attribute("totalImport", 2));
    }

    @Test
    @DisplayName("POST /import-export/import/confirm with session data should import")
    void confirm_withSessionData_shouldImport() throws Exception {
        List<String[]> rows = Collections.singletonList(
                new String[]{"2026-01-01", "Test", "100.00", "DEBIT", "Food", "NuConta", "Única"}
        );
        when(importExportService.confirmImport(rows))
                .thenReturn(new ImportExportService.ImportResult(1, 0));
        when(transactionRepository.count()).thenReturn(91L);

        mockMvc.perform(post("/import-export/import/confirm")
                        .sessionAttr("importRows", rows)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("import-export"))
                .andExpect(model().attribute("hasPreview", false))
                .andExpect(model().attributeExists("success"));
    }

    // ---------------- Extrato do banco ----------------

    private static StatementImportService.Preview samplePreview() {
        return new StatementImportService.Preview("Itaú", false, "OFX (conta)", 0, java.util.List.of(
                new StatementImportService.Candidate(0, LocalDate.of(2026, 3, 5), "Salário", new BigDecimal("5000"),
                        TransactionType.INCOME, null, "Única", "F1", false, null),
                new StatementImportService.Candidate(1, LocalDate.of(2026, 3, 6), "iFood", new BigDecimal("40"),
                        TransactionType.DEBIT, "Alimentação", "Única", "F2", false, null),
                new StatementImportService.Candidate(2, LocalDate.of(2026, 3, 7), "Pag fatura", new BigDecimal("900"),
                        TransactionType.INVOICE_PAYMENT, null, "Única", "F3", false, null)));
    }

    @Test
    @DisplayName("POST /extrato/preview mostra a prévia e guarda na sessão")
    void statementPreview_rendersPreview() throws Exception {
        when(statementImportService.prepare(any(), eq("extrato.ofx"), eq("Itaú"))).thenReturn(samplePreview());
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(multipart("/import-export/extrato/preview")
                        .file(new MockMultipartFile("file", "extrato.ofx", "application/x-ofx", "OFX".getBytes()))
                        .param("conta", "Itaú")
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("import-preview"))
                .andExpect(model().attributeExists("preview", "categorias", "tipos"));

        org.assertj.core.api.Assertions.assertThat(session.getAttribute(ImportExportController.PREVIEW_SESSION_KEY))
                .isNotNull();
    }

    @Test
    @DisplayName("POST /extrato/preview com arquivo inválido volta com a mensagem de erro")
    void statementPreview_invalidFile() throws Exception {
        when(statementImportService.prepare(any(), anyString(), anyString()))
                .thenThrow(new StatementFormatException("Não encontrei as colunas"));

        mockMvc.perform(multipart("/import-export/extrato/preview")
                        .file(new MockMultipartFile("file", "x.csv", "text/csv", "a,b".getBytes()))
                        .param("conta", "Itaú")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/import-export"))
                .andExpect(flash().attribute("error", "Não encontrei as colunas"));
    }

    @Test
    @DisplayName("POST /extrato/confirm repassa seleção, tipos (incl. 'Não importar') e categorias")
    void statementConfirm_passesDecisions() throws Exception {
        var preview = samplePreview();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ImportExportController.PREVIEW_SESSION_KEY, preview);
        when(statementImportService.confirm(any(), any(), any(), any()))
                .thenReturn(new StatementImportService.Result(1, 2));

        mockMvc.perform(post("/import-export/extrato/confirm")
                        .param("incluir", "0", "1")
                        .param("tipo_0", "INCOME")
                        .param("tipo_1", "IGNORAR")
                        .param("tipo_2", "INVOICE_PAYMENT")
                        .param("categoria_0", "")
                        .param("categoria_1", "Lazer, Cultura")
                        .session(session)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/import-export"))
                .andExpect(flash().attribute("success", "1 lançamento(s) importado(s) em Itaú."));

        java.util.Map<Integer, TransactionType> tipos = new java.util.HashMap<>();
        tipos.put(0, TransactionType.INCOME);
        tipos.put(1, null);
        tipos.put(2, TransactionType.INVOICE_PAYMENT);
        verify(statementImportService).confirm(preview, Set.of(0, 1), tipos,
                Map.of(0, "", 1, "Lazer, Cultura"));
        org.assertj.core.api.Assertions.assertThat(session.getAttribute(ImportExportController.PREVIEW_SESSION_KEY))
                .isNull();
    }

    @Test
    @DisplayName("POST /extrato/confirm sem prévia na sessão pede para reenviar")
    void statementConfirm_withoutPreview() throws Exception {
        mockMvc.perform(post("/import-export/extrato/confirm").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
    }
}

package com.yipe.finance.controller;

import com.yipe.finance.entity.TransactionType;
import com.yipe.finance.importer.StatementFormatException;
import com.yipe.finance.repository.AccountRepository;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.CategoryRepository;
import com.yipe.finance.repository.TransactionRepository;
import com.yipe.finance.service.StatementImportService;
import com.yipe.finance.service.ImportExportService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

@Controller
@RequestMapping("/import-export")
public class ImportExportController {

    static final String PREVIEW_SESSION_KEY = "extratoPreview";

    private final TransactionRepository transactionRepository;
    private final ImportExportService importExportService;
    private final StatementImportService statementImportService;
    private final AccountRepository accountRepository;
    private final CardRepository cardRepository;
    private final CategoryRepository categoryRepository;

    public ImportExportController(TransactionRepository transactionRepository,
                                  ImportExportService importExportService,
                                  StatementImportService statementImportService,
                                  AccountRepository accountRepository,
                                  CardRepository cardRepository,
                                  CategoryRepository categoryRepository) {
        this.transactionRepository = transactionRepository;
        this.importExportService = importExportService;
        this.statementImportService = statementImportService;
        this.accountRepository = accountRepository;
        this.cardRepository = cardRepository;
        this.categoryRepository = categoryRepository;
    }

    @ModelAttribute
    public void commonAttributes(Model model) {
        model.addAttribute("contas", accountRepository.findAll());
        model.addAttribute("cartoes", cardRepository.findAll());
    }

    // ---------------- Extrato do banco (OFX/CSV) ----------------

    @PostMapping("/extrato/preview")
    public String statementPreview(@RequestParam MultipartFile file,
                                   @RequestParam String conta,
                                   HttpSession session,
                                   Model model,
                                   RedirectAttributes redirect) {
        try {
            StatementImportService.Preview preview =
                    statementImportService.prepare(file.getBytes(), file.getOriginalFilename(), conta);
            session.setAttribute(PREVIEW_SESSION_KEY, preview);
            model.addAttribute("activePage", "import-export");
            model.addAttribute("preview", preview);
            model.addAttribute("categorias", categoryRepository.findAll());
            model.addAttribute("tipos", TransactionType.values());
            return "import-preview";
        } catch (StatementFormatException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        } catch (IOException e) {
            redirect.addFlashAttribute("error", "Não consegui ler o arquivo enviado.");
        }
        return "redirect:/import-export";
    }

    @PostMapping("/extrato/confirm")
    public String statementConfirm(@RequestParam MultiValueMap<String, String> params,
                                   HttpSession session,
                                   RedirectAttributes redirect) {
        StatementImportService.Preview preview =
                (StatementImportService.Preview) session.getAttribute(PREVIEW_SESSION_KEY);
        if (preview == null) {
            redirect.addFlashAttribute("error", "A prévia expirou. Envie o arquivo novamente.");
            return "redirect:/import-export";
        }

        Set<Integer> incluir = new HashSet<>();
        for (String v : params.getOrDefault("incluir", List.of())) incluir.add(Integer.parseInt(v));
        Map<Integer, TransactionType> tipos = new HashMap<>();
        Map<Integer, String> categorias = new HashMap<>();
        for (StatementImportService.Candidate c : preview.candidatos()) {
            String tipo = params.getFirst("tipo_" + c.index());
            if (tipo != null) tipos.put(c.index(), "IGNORAR".equals(tipo) ? null : TransactionType.valueOf(tipo));
            String categoria = params.getFirst("categoria_" + c.index());
            if (categoria != null) categorias.put(c.index(), categoria);
        }

        StatementImportService.Result result = statementImportService.confirm(preview, incluir, tipos, categorias);
        session.removeAttribute(PREVIEW_SESSION_KEY);
        redirect.addFlashAttribute("success", result.importadas() + " lançamento(s) importado(s) em "
                + preview.conta() + ".");
        return "redirect:/import-export";
    }

    // ---------------- Backup do YIPE (CSV próprio) ----------------

    @GetMapping
    public String page(Model model) {
        model.addAttribute("activePage", "import-export");
        model.addAttribute("totalTransactions", transactionRepository.count());
        model.addAttribute("hasPreview", false);
        return "import-export";
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export() {
        String csv = importExportService.exportCsv();
        byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);
        String filename = "backup_" + LocalDate.now() + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(bytes);
    }

    @PostMapping("/import/preview")
    public String preview(@RequestParam MultipartFile file, HttpSession session, Model model) {
        model.addAttribute("activePage", "import-export");
        model.addAttribute("totalTransactions", transactionRepository.count());

        if (file.isEmpty()) {
            model.addAttribute("error", "Arquivo vazio.");
            return "import-export";
        }

        try {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8));
            List<String[]> rows = importExportService.parseRows(reader);
            reader.close();

            if (rows.isEmpty()) {
                model.addAttribute("error", "Nenhuma linha válida encontrada.");
                return "import-export";
            }

            session.setAttribute("importRows", rows);
            model.addAttribute("previewRows", importExportService.parsePreview(rows));
            model.addAttribute("totalImport", rows.size());
            model.addAttribute("hasPreview", true);

        } catch (Exception e) {
            model.addAttribute("error", "Erro ao ler CSV: " + e.getMessage());
        }

        return "import-export";
    }

    @PostMapping("/import/confirm")
    public String confirm(HttpSession session, Model model) {
        @SuppressWarnings("unchecked")
        List<String[]> rows = (List<String[]>) session.getAttribute("importRows");

        if (rows == null || rows.isEmpty()) {
            model.addAttribute("activePage", "import-export");
            model.addAttribute("totalTransactions", transactionRepository.count());
            model.addAttribute("error", "Nenhum dado para importar. Faça o upload primeiro.");
            return "import-export";
        }

        ImportExportService.ImportResult result = importExportService.confirmImport(rows);

        session.removeAttribute("importRows");

        model.addAttribute("activePage", "import-export");
        model.addAttribute("totalTransactions", transactionRepository.count());
        model.addAttribute("hasPreview", false);
        String msg = result.imported() + " transações importadas com sucesso!";
        if (result.skipped() > 0) {
            msg += " " + result.skipped() + " já existiam e foram ignoradas.";
        }
        model.addAttribute("success", msg);
        if (result.errors() > 0) {
            model.addAttribute("error", result.errors() + " linhas com erro foram ignoradas.");
        }
        return "import-export";
    }
}

package com.yipe.finance.controller;

import com.yipe.finance.entity.Salary;
import com.yipe.finance.repository.AccountRepository;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.CategoryRepository;
import com.yipe.finance.repository.SalaryRepository;
import com.yipe.finance.service.SettingsService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

@Controller
@RequestMapping("/settings")
public class SettingsController {

    private final CardRepository cardRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final SalaryRepository salaryRepository;
    private final SettingsService settingsService;

    public SettingsController(CardRepository cardRepository, AccountRepository accountRepository,
                              CategoryRepository categoryRepository, SalaryRepository salaryRepository,
                              SettingsService settingsService) {
        this.settingsService = settingsService;
        this.cardRepository = cardRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.salaryRepository = salaryRepository;
    }

    @GetMapping
    public String settings(@RequestParam(required = false) String editType,
                           @RequestParam(required = false) String editKey,
                           @RequestParam(required = false) Long editId,
                           Model model) {
        model.addAttribute("activePage", "settings");
        model.addAttribute("cards", cardRepository.findAll());
        model.addAttribute("accounts", accountRepository.findAll());
        model.addAttribute("categories", categoryRepository.findAll());
        model.addAttribute("salaries", salaryRepository.findAll());

        if ("card".equals(editType) && editKey != null) {
            model.addAttribute("editItem", cardRepository.findById(editKey).orElse(null));
            model.addAttribute("editSection", "cards");
        } else if ("account".equals(editType) && editKey != null) {
            model.addAttribute("editItem", accountRepository.findById(editKey).orElse(null));
            model.addAttribute("editSection", "accounts");
        } else if ("category".equals(editType) && editKey != null) {
            model.addAttribute("editItem", categoryRepository.findById(editKey).orElse(null));
            model.addAttribute("editSection", "categories");
        } else if ("salary".equals(editType) && editId != null) {
            model.addAttribute("editItem", salaryRepository.findById(editId).orElse(null));
            model.addAttribute("editSection", "salaries");
        }

        return "settings";
    }

    @PostMapping("/cards/save")
    public String saveCard(@RequestParam String nome,
                           @RequestParam String banco,
                           @RequestParam Integer diaFechamento,
                           @RequestParam Integer diaVencimento,
                           @RequestParam(defaultValue = "") String originalNome,
                           RedirectAttributes ra) {
        return run(ra, "cards", "Cartão salvo com sucesso!",
                () -> settingsService.saveCard(originalNome, nome, banco, diaFechamento, diaVencimento));
    }

    @PostMapping("/cards/delete")
    public String deleteCard(@RequestParam String nome, RedirectAttributes ra) {
        return run(ra, "cards", "Cartão removido!", () -> settingsService.deleteCard(nome));
    }

    @PostMapping("/accounts/save")
    public String saveAccount(@RequestParam String nome,
                              @RequestParam String tipo,
                              @RequestParam(defaultValue = "") String originalNome,
                              RedirectAttributes ra) {
        return run(ra, "accounts", "Conta salva com sucesso!",
                () -> settingsService.saveAccount(originalNome, nome, tipo));
    }

    @PostMapping("/accounts/delete")
    public String deleteAccount(@RequestParam String nome, RedirectAttributes ra) {
        return run(ra, "accounts", "Conta removida!", () -> settingsService.deleteAccount(nome));
    }

    @PostMapping("/categories/save")
    public String saveCategory(@RequestParam String nome,
                               @RequestParam(defaultValue = "") String originalNome,
                               RedirectAttributes ra) {
        return run(ra, "categories", "Categoria salva com sucesso!",
                () -> settingsService.saveCategory(originalNome, nome));
    }

    @PostMapping("/categories/delete")
    public String deleteCategory(@RequestParam String nome, RedirectAttributes ra) {
        return run(ra, "categories", "Categoria removida!", () -> settingsService.deleteCategory(nome));
    }

    /** Executa a ação e devolve sucesso ou o erro de validação como mensagem na tela. */
    private String run(RedirectAttributes ra, String section, String successMessage, Runnable action) {
        try {
            action.run();
            ra.addFlashAttribute("success", successMessage);
        } catch (SettingsService.SettingsException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/settings#" + section;
    }

    @PostMapping("/salaries/save")
    public String saveSalary(@RequestParam(required = false) Long id,
                             @RequestParam String nome,
                             @RequestParam Integer dia,
                             @RequestParam BigDecimal valor,
                             @RequestParam String conta,
                             RedirectAttributes ra) {
        Salary s = (id != null) ? salaryRepository.findById(id).orElse(new Salary()) : new Salary();
        s.setNome(nome);
        s.setDia(dia);
        s.setValor(valor);
        s.setConta(conta);
        salaryRepository.save(s);
        ra.addFlashAttribute("success", "Salário salvo com sucesso!");
        return "redirect:/settings#salaries";
    }

    @PostMapping("/salaries/delete")
    public String deleteSalary(@RequestParam Long id, RedirectAttributes ra) {
        salaryRepository.deleteById(id);
        ra.addFlashAttribute("success", "Salário removido!");
        return "redirect:/settings#salaries";
    }
}

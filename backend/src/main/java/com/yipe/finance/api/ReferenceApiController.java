package com.yipe.finance.api;

import com.yipe.finance.api.dto.ReferenceDtos.*;
import com.yipe.finance.entity.Salary;
import com.yipe.finance.exception.ResourceNotFoundException;
import com.yipe.finance.repository.AccountRepository;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.CategoryRepository;
import com.yipe.finance.repository.SalaryRepository;
import com.yipe.finance.service.SettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;

/**
 * Cadastros. Contas, cartões e categorias são identificados pelo nome (como nos lançamentos);
 * renomear via PUT atualiza os lançamentos em cascata, e excluir algo em uso responde 409.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Cadastros")
public class ReferenceApiController {

    private final AccountRepository accounts;
    private final CardRepository cards;
    private final CategoryRepository categories;
    private final SalaryRepository salaries;
    private final SettingsService settings;

    public ReferenceApiController(AccountRepository accounts, CardRepository cards, CategoryRepository categories,
                                  SalaryRepository salaries, SettingsService settings) {
        this.accounts = accounts;
        this.cards = cards;
        this.categories = categories;
        this.salaries = salaries;
        this.settings = settings;
    }

    @Operation(summary = "Tipos de lançamento e outros metadados para montar a interface")
    @GetMapping("/meta")
    public MetaDto meta() {
        return MetaDto.create();
    }

    // ---------- Contas ----------

    @GetMapping("/accounts")
    public List<AccountDto> listAccounts() {
        return accounts.findAll().stream().map(AccountDto::of).sorted(Comparator.comparing(AccountDto::name)).toList();
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDto createAccount(@Valid @RequestBody AccountDto body) {
        settings.saveAccount("", body.name(), body.type());
        return AccountDto.of(accounts.findById(body.name().trim()).orElseThrow());
    }

    @Operation(summary = "Edita ou renomeia uma conta (renomear atualiza os lançamentos)")
    @PutMapping("/accounts/{name}")
    public AccountDto updateAccount(@PathVariable String name, @Valid @RequestBody AccountDto body) {
        requireExists(accounts.existsById(name), "Conta", name);
        settings.saveAccount(name, body.name(), body.type());
        return AccountDto.of(accounts.findById(body.name().trim()).orElseThrow());
    }

    @DeleteMapping("/accounts/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@PathVariable String name) {
        requireExists(accounts.existsById(name), "Conta", name);
        settings.deleteAccount(name);
    }

    // ---------- Cartões ----------

    @GetMapping("/cards")
    public List<CardDto> listCards() {
        return cards.findAll().stream().map(CardDto::of).sorted(Comparator.comparing(CardDto::name)).toList();
    }

    @PostMapping("/cards")
    @ResponseStatus(HttpStatus.CREATED)
    public CardDto createCard(@Valid @RequestBody CardDto body) {
        settings.saveCard("", body.name(), body.bank(), body.closingDay(), body.dueDay());
        return CardDto.of(cards.findById(body.name().trim()).orElseThrow());
    }

    @PutMapping("/cards/{name}")
    public CardDto updateCard(@PathVariable String name, @Valid @RequestBody CardDto body) {
        requireExists(cards.existsById(name), "Cartão", name);
        settings.saveCard(name, body.name(), body.bank(), body.closingDay(), body.dueDay());
        return CardDto.of(cards.findById(body.name().trim()).orElseThrow());
    }

    @DeleteMapping("/cards/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCard(@PathVariable String name) {
        requireExists(cards.existsById(name), "Cartão", name);
        settings.deleteCard(name);
    }

    // ---------- Categorias ----------

    @GetMapping("/categories")
    public List<CategoryDto> listCategories() {
        return categories.findAll().stream().map(CategoryDto::of).sorted(Comparator.comparing(CategoryDto::name)).toList();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryDto createCategory(@Valid @RequestBody CategoryDto body) {
        settings.saveCategory("", body.name());
        return new CategoryDto(body.name().trim());
    }

    @PutMapping("/categories/{name}")
    public CategoryDto renameCategory(@PathVariable String name, @Valid @RequestBody CategoryDto body) {
        requireExists(categories.existsById(name), "Categoria", name);
        settings.saveCategory(name, body.name());
        return new CategoryDto(body.name().trim());
    }

    @DeleteMapping("/categories/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable String name) {
        requireExists(categories.existsById(name), "Categoria", name);
        settings.deleteCategory(name);
    }

    // ---------- Salários ----------

    @GetMapping("/salaries")
    public List<SalaryDto> listSalaries() {
        return salaries.findAll().stream().map(SalaryDto::of).toList();
    }

    @PostMapping("/salaries")
    @ResponseStatus(HttpStatus.CREATED)
    public SalaryDto createSalary(@Valid @RequestBody SalaryDto body) {
        return SalaryDto.of(salaries.save(apply(new Salary(), body)));
    }

    @PutMapping("/salaries/{id}")
    public SalaryDto updateSalary(@PathVariable Long id, @Valid @RequestBody SalaryDto body) {
        Salary s = salaries.findById(id).orElseThrow(() -> new ResourceNotFoundException("Salário", id));
        return SalaryDto.of(salaries.save(apply(s, body)));
    }

    @DeleteMapping("/salaries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSalary(@PathVariable Long id) {
        requireExists(salaries.existsById(id), "Salário", id);
        salaries.deleteById(id);
    }

    private static Salary apply(Salary s, SalaryDto body) {
        s.setNome(body.name());
        s.setDia(body.day());
        s.setValor(body.amount());
        s.setConta(body.account());
        return s;
    }

    private static void requireExists(boolean exists, String what, Object id) {
        if (!exists) throw new ResourceNotFoundException(what, id);
    }
}

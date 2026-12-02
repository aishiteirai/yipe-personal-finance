package com.yipe.finance.service;

import com.yipe.finance.entity.Account;
import com.yipe.finance.entity.Card;
import com.yipe.finance.entity.Category;
import com.yipe.finance.repository.AccountRepository;
import com.yipe.finance.repository.CardRepository;
import com.yipe.finance.repository.CategoryRepository;
import com.yipe.finance.repository.SalaryRepository;
import com.yipe.finance.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de cartões, contas e categorias.
 *
 * <p>Os lançamentos guardam o <b>nome</b> da conta/cartão/categoria. Por isso renomear precisa atualizar os
 * lançamentos (e salários) em cascata, e excluir algo em uso é bloqueado para não deixar lançamentos órfãos.
 * Contas e cartões dividem o mesmo campo {@code transacoes.conta}, então seus nomes não podem coincidir.
 */
@Service
public class SettingsService {

    private final CardRepository cardRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final SalaryRepository salaryRepository;
    private final TransactionRepository transactionRepository;
    private final BudgetSettingsService budgetSettings;

    public SettingsService(CardRepository cardRepository, AccountRepository accountRepository,
                           CategoryRepository categoryRepository, SalaryRepository salaryRepository,
                           TransactionRepository transactionRepository, BudgetSettingsService budgetSettings) {
        this.budgetSettings = budgetSettings;
        this.cardRepository = cardRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.salaryRepository = salaryRepository;
        this.transactionRepository = transactionRepository;
    }

    /** Erro de validação para mostrar ao usuário. */
    public static class SettingsException extends RuntimeException {
        public SettingsException(String message) { super(message); }
    }

    // ---------- Cartões ----------

    @Transactional
    public void saveCard(String originalNome, String nome, String banco, int diaFechamento, int diaVencimento) {
        nome = requireName(nome);
        validateDay(diaFechamento, "fechamento");
        validateDay(diaVencimento, "vencimento");
        boolean renaming = isRename(originalNome, nome);
        boolean creating = isBlank(originalNome);

        if ((creating || renaming) && (cardRepository.existsById(nome) || accountRepository.existsById(nome))) {
            throw new SettingsException("Já existe uma conta ou cartão chamado \"" + nome + "\".");
        }
        cardRepository.save(new Card(nome, banco, diaFechamento, diaVencimento));
        if (renaming) {
            transactionRepository.renameConta(originalNome, nome);
            cardRepository.deleteById(originalNome);
        }
    }

    @Transactional
    public void deleteCard(String nome) {
        long uses = transactionRepository.countByConta(nome);
        if (uses > 0) {
            throw new SettingsException("O cartão \"" + nome + "\" tem " + uses
                    + " lançamento(s). Renomeie em vez de excluir, ou mova os lançamentos no Extrato.");
        }
        cardRepository.deleteById(nome);
    }

    // ---------- Contas ----------

    @Transactional
    public void saveAccount(String originalNome, String nome, String tipo) {
        nome = requireName(nome);
        boolean renaming = isRename(originalNome, nome);
        boolean creating = isBlank(originalNome);

        if ((creating || renaming) && (accountRepository.existsById(nome) || cardRepository.existsById(nome))) {
            throw new SettingsException("Já existe uma conta ou cartão chamado \"" + nome + "\".");
        }
        accountRepository.save(new Account(nome, tipo));
        if (renaming) {
            transactionRepository.renameConta(originalNome, nome);
            salaryRepository.renameConta(originalNome, nome);
            accountRepository.deleteById(originalNome);
        }
    }

    @Transactional
    public void deleteAccount(String nome) {
        long uses = transactionRepository.countByConta(nome);
        long salaries = salaryRepository.countByConta(nome);
        if (uses > 0 || salaries > 0) {
            throw new SettingsException("A conta \"" + nome + "\" está em uso (" + uses + " lançamento(s), "
                    + salaries + " salário(s)). Renomeie em vez de excluir.");
        }
        accountRepository.deleteById(nome);
    }

    // ---------- Categorias ----------

    @Transactional
    public void saveCategory(String originalNome, String nome) {
        nome = requireName(nome);
        boolean renaming = isRename(originalNome, nome);
        boolean creating = isBlank(originalNome);

        if ((creating || renaming) && categoryRepository.existsById(nome)) {
            throw new SettingsException("Já existe uma categoria chamada \"" + nome + "\".");
        }
        categoryRepository.save(new Category(nome));
        if (renaming) {
            transactionRepository.renameCategoria(originalNome, nome);
            budgetSettings.renameCategory(originalNome, nome);
            categoryRepository.deleteById(originalNome);
        }
    }

    @Transactional
    public void deleteCategory(String nome) {
        long uses = transactionRepository.countByCategoria(nome);
        if (uses > 0) {
            throw new SettingsException("A categoria \"" + nome + "\" tem " + uses
                    + " lançamento(s). Renomeie em vez de excluir, ou recategorize no Extrato.");
        }
        categoryRepository.deleteById(nome);
        budgetSettings.removeCategory(nome);
    }

    // ---------- helpers ----------

    private static String requireName(String nome) {
        if (isBlank(nome)) throw new SettingsException("Informe um nome.");
        return nome.trim();
    }

    private static void validateDay(int day, String label) {
        if (day < 1 || day > 31) throw new SettingsException("Dia de " + label + " deve estar entre 1 e 31.");
    }

    private static boolean isRename(String originalNome, String nome) {
        return !isBlank(originalNome) && !originalNome.equals(nome);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}

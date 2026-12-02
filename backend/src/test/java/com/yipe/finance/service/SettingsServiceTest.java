package com.yipe.finance.service;

import com.yipe.finance.entity.*;
import com.yipe.finance.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Testa contra o banco (H2) para provar que a cascata realmente atualiza os lançamentos. */
@DataJpaTest
@Import({SettingsService.class, BudgetSettingsService.class})
class SettingsServiceTest {

    @Autowired SettingsService service;
    @Autowired TestEntityManager em;
    @Autowired TransactionRepository transactions;
    @Autowired SalaryRepository salaries;
    @Autowired CategoryRepository categories;
    @Autowired AccountRepository accounts;
    @Autowired CardRepository cards;

    @BeforeEach
    void setUp() {
        em.persist(new Category("Lazer"));
        em.persist(new Category("Alimentação"));
        em.persist(new Account("Itaú", "Banco"));
        em.persist(new Card("Cartão Nubank", "Nubank", 25, 5));
        em.persist(tx(TransactionType.DEBIT, "Itaú", "Lazer"));
        em.persist(tx(TransactionType.DEBIT, "Itaú", "Lazer"));
        em.persist(tx(TransactionType.CREDIT, "Cartão Nubank", "Alimentação"));
        Salary s = new Salary();
        s.setNome("Salário"); s.setDia(5); s.setValor(BigDecimal.valueOf(5000)); s.setConta("Itaú");
        em.persist(s);
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("renomear categoria atualiza os lançamentos (antes ficavam órfãos)")
    void renameCategory_cascadesToTransactions() {
        service.saveCategory("Lazer", "Diversão");
        em.flush(); em.clear();

        assertThat(categories.existsById("Lazer")).isFalse();
        assertThat(categories.existsById("Diversão")).isTrue();
        assertThat(transactions.countByCategoria("Diversão")).isEqualTo(2);
        assertThat(transactions.countByCategoria("Lazer")).isZero();
    }

    @Test
    @DisplayName("renomear conta atualiza lançamentos e salários")
    void renameAccount_cascadesToTransactionsAndSalaries() {
        service.saveAccount("Itaú", "Itaú Personnalité", "Banco");
        em.flush(); em.clear();

        assertThat(accounts.existsById("Itaú")).isFalse();
        assertThat(transactions.countByConta("Itaú Personnalité")).isEqualTo(2);
        assertThat(salaries.countByConta("Itaú Personnalité")).isEqualTo(1);
    }

    @Test
    @DisplayName("renomear cartão atualiza as compras no crédito")
    void renameCard_cascadesToTransactions() {
        service.saveCard("Cartão Nubank", "Nubank Roxinho", "Nubank", 25, 5);
        em.flush(); em.clear();

        assertThat(cards.existsById("Cartão Nubank")).isFalse();
        assertThat(transactions.countByConta("Nubank Roxinho")).isEqualTo(1);
    }

    @Test
    @DisplayName("editar sem trocar o nome só atualiza os dados")
    void editCardWithoutRename_updatesFields() {
        service.saveCard("Cartão Nubank", "Cartão Nubank", "Nubank", 20, 28);
        em.flush(); em.clear();

        Card c = cards.findById("Cartão Nubank").orElseThrow();
        assertThat(c.getDiaFechamento()).isEqualTo(20);
        assertThat(c.getDiaVencimento()).isEqualTo(28);
    }

    @Test
    @DisplayName("não deixa renomear para um nome que já existe (evita mesclar sem querer)")
    void renameToExistingName_isRejected() {
        assertThatThrownBy(() -> service.saveCategory("Lazer", "Alimentação"))
                .isInstanceOf(SettingsService.SettingsException.class);
        assertThatThrownBy(() -> service.saveAccount("", "Cartão Nubank", "Banco"))
                .isInstanceOf(SettingsService.SettingsException.class)
                .hasMessageContaining("conta ou cartão");
    }

    @Test
    @DisplayName("criar com nome duplicado é rejeitado em vez de sobrescrever")
    void createDuplicate_isRejected() {
        assertThatThrownBy(() -> service.saveCard("", "Cartão Nubank", "Outro", 1, 10))
                .isInstanceOf(SettingsService.SettingsException.class);
        assertThat(cards.findById("Cartão Nubank").orElseThrow().getBanco()).isEqualTo("Nubank");
    }

    @Test
    @DisplayName("excluir categoria/conta/cartão em uso é bloqueado")
    void deleteInUse_isBlocked() {
        assertThatThrownBy(() -> service.deleteCategory("Lazer"))
                .isInstanceOf(SettingsService.SettingsException.class)
                .hasMessageContaining("2 lançamento");
        assertThatThrownBy(() -> service.deleteAccount("Itaú"))
                .isInstanceOf(SettingsService.SettingsException.class);
        assertThatThrownBy(() -> service.deleteCard("Cartão Nubank"))
                .isInstanceOf(SettingsService.SettingsException.class);
    }

    @Test
    @DisplayName("excluir algo sem uso funciona")
    void deleteUnused_works() {
        service.saveCategory("", "Viagem");
        service.deleteCategory("Viagem");
        assertThat(categories.existsById("Viagem")).isFalse();
    }

    @Test
    @DisplayName("dia de fechamento inválido é rejeitado")
    void invalidClosingDay_isRejected() {
        assertThatThrownBy(() -> service.saveCard("", "Novo", "Banco", 0, 10))
                .isInstanceOf(SettingsService.SettingsException.class);
    }

    private static Transaction tx(TransactionType tipo, String conta, String categoria) {
        Transaction t = new Transaction();
        t.setData(LocalDate.of(2026, 3, 10));
        t.setTipo(tipo);
        t.setValor(BigDecimal.TEN);
        t.setConta(conta);
        t.setCategoria(categoria);
        t.setDescricao("teste");
        return t;
    }
}

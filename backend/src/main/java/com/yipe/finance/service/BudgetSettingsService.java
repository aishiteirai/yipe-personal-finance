package com.yipe.finance.service;

import com.yipe.finance.entity.BudgetSettings;
import com.yipe.finance.entity.Category;
import com.yipe.finance.repository.BudgetSettingsRepository;
import com.yipe.finance.repository.CategoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Lê e grava a configuração do orçamento. Sem configuração salva, usa 50/30/20 e as categorias padrão. */
@Service
public class BudgetSettingsService {

    private static final List<String> DEFAULT_NEEDS = List.of("Transporte", "Alimentação");
    private static final List<String> DEFAULT_WANTS = List.of("Lazer", "Bobeiras", "Presentes");

    private final BudgetSettingsRepository repository;
    private final CategoryRepository categories;

    public BudgetSettingsService(BudgetSettingsRepository repository, CategoryRepository categories) {
        this.repository = repository;
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public BudgetSettings current() {
        return repository.findById(BudgetSettings.SINGLETON_ID).orElseGet(() -> {
            Set<String> existing = existingCategories();
            return new BudgetSettings(50, 30, 20, null,
                    DEFAULT_NEEDS.stream().filter(existing::contains).toList(),
                    DEFAULT_WANTS.stream().filter(existing::contains).toList());
        });
    }

    /**
     * Salva a configuração. Porcentagens devem ser ≥ 0 e somar 100; categorias inexistentes são descartadas;
     * uma categoria não pode estar em "necessidades" e "desejos" ao mesmo tempo.
     */
    @Transactional
    public BudgetSettings save(int needs, int wants, int invest, BigDecimal baseIncome,
                               List<String> needsCategories, List<String> wantsCategories) {
        if (needs < 0 || wants < 0 || invest < 0 || needs + wants + invest != 100) {
            throw new IllegalArgumentException("As porcentagens devem ser positivas e somar 100.");
        }
        if (baseIncome != null && baseIncome.signum() <= 0) {
            throw new IllegalArgumentException("A renda base deve ser maior que zero (ou vazia para usar a do mês).");
        }
        Set<String> existing = existingCategories();
        List<String> n = needsCategories == null ? List.of() : needsCategories.stream().filter(existing::contains).distinct().toList();
        List<String> w = wantsCategories == null ? List.of() : wantsCategories.stream().filter(existing::contains).distinct().toList();
        if (n.stream().anyMatch(w::contains)) {
            throw new IllegalArgumentException("Uma categoria não pode ser necessidade e desejo ao mesmo tempo.");
        }
        return repository.save(new BudgetSettings(needs, wants, invest, baseIncome, n, w));
    }

    /** Chamado ao renomear/excluir categoria, para a configuração não ficar com nomes antigos. */
    @Transactional
    public void renameCategory(String oldName, String newName) {
        repository.findById(BudgetSettings.SINGLETON_ID).ifPresent(s -> {
            s.setCategoriasNecessidades(replace(s.getCategoriasNecessidades(), oldName, newName));
            s.setCategoriasDesejos(replace(s.getCategoriasDesejos(), oldName, newName));
        });
    }

    @Transactional
    public void removeCategory(String name) {
        repository.findById(BudgetSettings.SINGLETON_ID).ifPresent(s -> {
            s.setCategoriasNecessidades(s.getCategoriasNecessidades().stream().filter(c -> !c.equals(name)).toList());
            s.setCategoriasDesejos(s.getCategoriasDesejos().stream().filter(c -> !c.equals(name)).toList());
        });
    }

    private static List<String> replace(List<String> list, String oldName, String newName) {
        return list.stream().map(c -> c.equals(oldName) ? newName : c).toList();
    }

    private Set<String> existingCategories() {
        return categories.findAll().stream().map(Category::getNome).collect(Collectors.toSet());
    }
}

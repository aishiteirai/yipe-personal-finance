package com.yipe.finance.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/** Configuração do orçamento 50/30/20. Existe no máximo uma linha (id = 1). */
@Entity
@Table(name = "orcamento_config")
public class BudgetSettings {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Column(name = "pct_necessidades", nullable = false)
    private int pctNecessidades;

    @Column(name = "pct_desejos", nullable = false)
    private int pctDesejos;

    @Column(name = "pct_investimentos", nullable = false)
    private int pctInvestimentos;

    @Column(name = "renda_base", precision = 12, scale = 2)
    private BigDecimal rendaBase;

    @Column(name = "categorias_necessidades", length = 2000, nullable = false)
    private String categoriasNecessidades = "";

    @Column(name = "categorias_desejos", length = 2000, nullable = false)
    private String categoriasDesejos = "";

    public BudgetSettings() {}

    public BudgetSettings(int needs, int wants, int invest, BigDecimal baseIncome,
                          List<String> needsCategories, List<String> wantsCategories) {
        this.pctNecessidades = needs;
        this.pctDesejos = wants;
        this.pctInvestimentos = invest;
        this.rendaBase = baseIncome;
        setCategoriasNecessidades(needsCategories);
        setCategoriasDesejos(wantsCategories);
    }

    public Long getId() { return id; }
    public int getPctNecessidades() { return pctNecessidades; }
    public int getPctDesejos() { return pctDesejos; }
    public int getPctInvestimentos() { return pctInvestimentos; }
    public BigDecimal getRendaBase() { return rendaBase; }

    public List<String> getCategoriasNecessidades() { return split(categoriasNecessidades); }
    public List<String> getCategoriasDesejos() { return split(categoriasDesejos); }

    public void setCategoriasNecessidades(List<String> categorias) { this.categoriasNecessidades = join(categorias); }
    public void setCategoriasDesejos(List<String> categorias) { this.categoriasDesejos = join(categorias); }

    private static List<String> split(String s) {
        return s == null || s.isEmpty() ? List.of() : Arrays.stream(s.split("\n")).filter(x -> !x.isBlank()).toList();
    }

    private static String join(List<String> list) {
        return list == null ? "" : String.join("\n", list.stream().map(String::trim).filter(x -> !x.isEmpty()).distinct().toList());
    }
}

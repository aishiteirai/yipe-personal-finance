package com.yipe.finance.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Map;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    /**
     * Endereços das telas antigas (removidas na etapa 5) → telas novas equivalentes. Mantém favoritos e
     * apps antigos funcionando (o app Android até a etapa 3 abria /dashboard).
     */
    static final Map<String, String> LEGACY = Map.of(
            "/dashboard", "/app/inicio",
            "/statement", "/app/extrato",
            "/transactions", "/app/lancar",
            "/invoices", "/app/faturas",
            "/budget", "/app/orcamento",
            "/import-export", "/app/importar",
            "/settings", "/app/configuracoes",
            "/login", "/app/");

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/", "/app/");
        LEGACY.forEach(registry::addRedirectViewController);
    }
}

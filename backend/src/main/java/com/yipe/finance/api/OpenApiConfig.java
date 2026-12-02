package com.yipe.finance.api;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;

/** Documentação da API em /swagger-ui.html (JSON em /v3/api-docs). */
@Configuration
@PropertySource("classpath:springdoc.properties")
public class OpenApiConfig {

    /** Corpos de requisição: a obrigatoriedade vem das validações (@NotNull, @NotBlank...). */
    private static final Set<String> REQUEST_SCHEMAS = Set.of("LoginRequest", "CreateTransaction",
            "UpdateTransaction", "Recurrence", "BulkUpdate", "PaymentRequest", "ImportConfirm", "BudgetSettingsDto");

    @Bean
    public OpenAPI yipeOpenApi() {
        return new OpenAPI()
                .info(new Info().title("YIPE API").version("v1")
                        .description("API do YIPE. Faça POST /api/v1/auth/login e envie o token em "
                                + "Authorization: Bearer <token>. Dinheiro é string decimal; datas são ISO."))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }

    /**
     * Deixa a especificação fiel ao JSON real, para os tipos TypeScript gerados serem precisos:
     * <ul>
     *   <li>dinheiro (format "decimal") é string, não number;</li>
     *   <li>nas respostas, todo campo está sempre presente: vira obrigatório. Os marcados
     *       {@code @Schema(nullable = true)} chegam ao TypeScript como {@code T | null}.</li>
     * </ul>
     */
    @Bean
    @SuppressWarnings({"rawtypes", "unchecked"})
    public OpenApiCustomizer accurateSchemas() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) return;
            openApi.getComponents().getSchemas().forEach((name, schema) -> {
                Map<String, Schema> props = schema.getProperties();
                if (props == null) return;
                props.values().forEach(p -> {
                    if ("decimal".equals(p.getFormat())) p.setType("string");
                });
                if (!REQUEST_SCHEMAS.contains(name)) {
                    // O Jackson sempre escreve todos os campos (inclusive null): todos são obrigatórios.
                    schema.setRequired(new ArrayList<>(props.keySet()));
                }
            });
        };
    }
}

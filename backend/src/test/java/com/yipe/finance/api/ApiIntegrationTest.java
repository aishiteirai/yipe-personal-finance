package com.yipe.finance.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yipe.finance.repository.ApiTokenRepository;
import com.yipe.finance.security.ApiTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;

import static com.yipe.finance.importer.StatementReaderTest.fixture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testa a API de ponta a ponta: aplicação inteira, banco H2, filtros de segurança reais (token, CORS).
 * Cada teste roda numa transação desfeita ao final.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ApiTokenRepository tokens;
    @Autowired ApiTokenService tokenService;
    @Autowired PasswordEncoder passwordEncoder;

    String token;

    @BeforeEach
    void login() throws Exception {
        token = loginAs("admin", "admin");
    }

    private String loginAs(String user, String password) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user + "\",\"password\":\"" + password + "\",\"device\":\"Teste\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder b) {
        return b.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private JsonNode body(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private JsonNode createTransaction(String payload) throws Exception {
        return body(mvc.perform(auth(post("/api/v1/transactions")).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated()).andReturn());
    }

    @Nested
    @DisplayName("Autenticação")
    class Auth {

        @Test
        @DisplayName("sem token: 401 em JSON (Problem Details)")
        void withoutToken() throws Exception {
            mvc.perform(get("/api/v1/transactions"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(401));
        }

        @Test
        @DisplayName("token inválido: 401")
        void invalidToken() throws Exception {
            mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer nao-existe"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("senha errada: 401 sem token")
        void wrongPassword() throws Exception {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"admin\",\"password\":\"errada\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.token").doesNotExist())
                    .andExpect(jsonPath("$.detail").value("Usuário ou senha inválidos."));
        }

        @Test
        @DisplayName("login devolve token que identifica o usuário; o banco guarda só o hash")
        void loginAndMe() throws Exception {
            mvc.perform(auth(get("/api/v1/auth/me")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.username").value("admin"));
            assertThat(tokens.findAll()).noneMatch(t -> t.getTokenHash().equals(token));
            assertThat(tokens.findAll()).anyMatch(t -> "Teste".equals(t.getDispositivo()));
        }

        @Test
        @DisplayName("logout revoga o próprio token")
        void logoutRevokes() throws Exception {
            mvc.perform(auth(post("/api/v1/auth/logout"))).andExpect(status().isNoContent());
            mvc.perform(auth(get("/api/v1/auth/me"))).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("trocar a senha revoga os tokens antigos na inicialização")
        void credentialChangeRevokes() throws Exception {
            ApiTokenService withNewPassword = new ApiTokenService(tokens, passwordEncoder, "admin", "nova-senha");
            assertThat(withNewPassword.revokeTokensFromOldCredentials()).isGreaterThanOrEqualTo(1);
            mvc.perform(auth(get("/api/v1/auth/me"))).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("mesmas credenciais: nada é revogado")
        void sameCredentialsKeepTokens() throws Exception {
            assertThat(tokenService.revokeTokensFromOldCredentials()).isZero();
            mvc.perform(auth(get("/api/v1/auth/me"))).andExpect(status().isOk());
        }

        @Test
        @DisplayName("CORS: app (https://localhost) liberado, outras origens não")
        void cors() throws Exception {
            mvc.perform(options("/api/v1/transactions")
                            .header(HttpHeaders.ORIGIN, "https://localhost")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://localhost"));
            mvc.perform(options("/api/v1/transactions")
                            .header(HttpHeaders.ORIGIN, "https://site-malicioso.com")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("endereços das telas antigas redirecionam para as telas novas")
        void legacyUrlsRedirect() throws Exception {
            mvc.perform(get("/")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/app/"));
            mvc.perform(get("/dashboard")).andExpect(redirectedUrl("/app/inicio"));
            mvc.perform(get("/statement")).andExpect(redirectedUrl("/app/extrato"));
            mvc.perform(get("/invoices")).andExpect(redirectedUrl("/app/faturas"));
            mvc.perform(get("/login")).andExpect(redirectedUrl("/app/"));
        }

        @Test
        @DisplayName("documentação da API exige usuário e senha (HTTP Basic); não há mais login por sessão")
        void docsRequireBasicAuth() throws Exception {
            mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
            mvc.perform(get("/v3/api-docs").with(org.springframework.security.test.web.servlet.request
                            .SecurityMockMvcRequestPostProcessors.httpBasic("admin", "errada")))
                    .andExpect(status().isUnauthorized());
            mvc.perform(get("/v3/api-docs").with(org.springframework.security.test.web.servlet.request
                            .SecurityMockMvcRequestPostProcessors.httpBasic("admin", "admin")))
                    .andExpect(status().isOk());
            mvc.perform(post("/login").param("username", "admin").param("password", "admin"))
                    .andExpect(status().is4xxClientError());
        }

        @Test
        @DisplayName("rota inexistente da API: 404 em JSON")
        void unknownRoute() throws Exception {
            mvc.perform(auth(get("/api/v1/nao-existe")))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
        }
    }

    @Nested
    @DisplayName("Lançamentos")
    class Transactions {

        @Test
        @DisplayName("cria e devolve dinheiro como string decimal e data ISO")
        void create() throws Exception {
            JsonNode created = createTransaction("""
                    {"type":"DEBIT","date":"2026-03-10","amount":"45.90","category":"Alimentação",
                     "account":"Itaú","description":"Padaria"}""");
            assertThat(created).hasSize(1);
            assertThat(created.get(0).get("amount").isTextual()).isTrue();
            assertThat(created.get(0).get("amount").asText()).isEqualTo("45.90");
            assertThat(created.get(0).get("date").asText()).isEqualTo("2026-03-10");
            assertThat(created.get(0).get("typeLabel").asText()).isEqualTo("Débito/Pix");
            assertThat(created.get(0).get("installment").asText()).isEqualTo("Única");
        }

        @Test
        @DisplayName("dinheiro sempre com 2 casas, inclusive zero")
        void moneyScale() throws Exception {
            JsonNode created = createTransaction("""
                    {"type":"DEBIT","date":"2026-03-10","amount":7,"account":"Itaú","description":"Café"}""");
            assertThat(created.get(0).get("amount").asText()).isEqualTo("7.00");
            mvc.perform(auth(get("/api/v1/dashboard")).param("year", "2030").param("month", "1"))
                    .andExpect(jsonPath("$.monthTotals.income").value("0.00"));
        }

        @Test
        @DisplayName("parcelado em 3x cria 3 lançamentos 1/3, 2/3, 3/3 em meses seguidos")
        void installments() throws Exception {
            JsonNode created = createTransaction("""
                    {"type":"CREDIT","date":"2026-01-31","amount":300,"category":"Lazer","account":"Cartão Nubank",
                     "description":"Fone","recurrence":{"kind":"INSTALLMENTS","months":3}}""");
            assertThat(created).hasSize(3);
            assertThat(created.get(0).get("installment").asText()).isEqualTo("1/3");
            assertThat(created.get(2).get("installment").asText()).isEqualTo("3/3");
            assertThat(created.get(0).get("amount").asText()).isEqualTo("100.00");
            assertThat(created.get(1).get("date").asText()).isEqualTo("2026-02-28");
        }

        @Test
        @DisplayName("validação: 400 com os campos inválidos")
        void validation() throws Exception {
            mvc.perform(auth(post("/api/v1/transactions")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"type\":\"DEBIT\",\"amount\":\"-5\",\"account\":\"\",\"description\":\"x\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.amount").exists())
                    .andExpect(jsonPath("$.errors.date").exists())
                    .andExpect(jsonPath("$.errors.account").exists());
        }

        @Test
        @DisplayName("JSON malformado ou tipo inexistente: 400")
        void malformed() throws Exception {
            mvc.perform(auth(post("/api/v1/transactions")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"type\":\"NAO_EXISTE\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("busca: texto, período, tipo, ordenação e paginação")
        void search() throws Exception {
            createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-03-01\",\"amount\":10,\"account\":\"Itaú\",\"description\":\"Uber para o trabalho\"}");
            createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-03-05\",\"amount\":20,\"account\":\"Itaú\",\"description\":\"UBER volta\"}");
            createTransaction("{\"type\":\"INCOME\",\"date\":\"2026-03-05\",\"amount\":5000,\"account\":\"Itaú\",\"description\":\"Salário\"}");
            createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-04-01\",\"amount\":30,\"account\":\"Itaú\",\"description\":\"Uber abril\"}");

            mvc.perform(auth(get("/api/v1/transactions")).param("q", "uber").param("year", "2026").param("month", "3"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(2))
                    .andExpect(jsonPath("$.items[0].description").value("UBER volta"))   // mais recente primeiro
                    .andExpect(jsonPath("$.items[1].description").value("Uber para o trabalho"));

            mvc.perform(auth(get("/api/v1/transactions")).param("type", "INCOME").param("q", "salário"))
                    .andExpect(jsonPath("$.totalItems").value(1));

            mvc.perform(auth(get("/api/v1/transactions")).param("q", "uber").param("size", "1").param("page", "1"))
                    .andExpect(jsonPath("$.items", hasSize(1)))
                    .andExpect(jsonPath("$.totalItems").value(3))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andExpect(jsonPath("$.page").value(1));

            mvc.perform(auth(get("/api/v1/transactions")).param("q", "50%_"))
                    .andExpect(jsonPath("$.totalItems").value(0));   // curingas do LIKE são escapados
        }

        @Test
        @DisplayName("edita, exclui e 404 para id inexistente")
        void updateAndDelete() throws Exception {
            long id = createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-03-01\",\"amount\":10,\"account\":\"Itaú\",\"description\":\"Café\"}")
                    .get(0).get("id").asLong();

            mvc.perform(auth(put("/api/v1/transactions/" + id)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"type\":\"DEBIT\",\"date\":\"2026-03-02\",\"amount\":\"12.50\",\"category\":\"Alimentação\",\"account\":\"Nubank\",\"description\":\"Café da manhã\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.amount").value("12.50"))
                    .andExpect(jsonPath("$.account").value("Nubank"))
                    .andExpect(jsonPath("$.category").value("Alimentação"));

            mvc.perform(auth(delete("/api/v1/transactions/" + id))).andExpect(status().isNoContent());
            mvc.perform(auth(get("/api/v1/transactions/" + id))).andExpect(status().isNotFound());
            mvc.perform(auth(delete("/api/v1/transactions/" + id))).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("reestruturar parcelas: lista o grupo e refaz com novo dia, quantidade, valor e cartão")
        void restructureInstallments() throws Exception {
            JsonNode created = createTransaction("""
                    {"type":"CREDIT","date":"2026-01-10","amount":"300.00","account":"Cartão Nubank",
                     "description":"Celular","recurrence":{"kind":"INSTALLMENTS","months":3}}""");
            long id = created.get(1).get("id").asLong();

            mvc.perform(auth(get("/api/v1/transactions/" + id + "/installments")))
                    .andExpect(jsonPath("$", hasSize(3)))
                    .andExpect(jsonPath("$[0].installment").value("1/3"));

            mvc.perform(auth(post("/api/v1/transactions/" + id + "/installments/restructure"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"day\":31,\"count\":4,\"amount\":\"80.00\",\"account\":\"Cartão Nubank\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(4)))
                    .andExpect(jsonPath("$[3].installment").value("4/4"))
                    .andExpect(jsonPath("$[1].date").value("2026-02-28"))   // dia 31 em fevereiro
                    .andExpect(jsonPath("$[0].amount").value("80.00"));

            mvc.perform(auth(get("/api/v1/transactions")).param("q", "Celular"))
                    .andExpect(jsonPath("$.totalItems").value(4));

            long single = createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-01-10\",\"amount\":10,\"account\":\"Itaú\",\"description\":\"Avulso\"}")
                    .get(0).get("id").asLong();
            mvc.perform(auth(post("/api/v1/transactions/" + single + "/installments/restructure"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"day\":5,\"count\":2,\"amount\":\"5\",\"account\":\"Itaú\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Este lançamento não é parcelado."));
            mvc.perform(auth(post("/api/v1/transactions/" + id + "/installments/restructure"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"day\":40,\"count\":0,\"amount\":\"-1\",\"account\":\"\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("alteração em massa de categoria")
        void bulkUpdate() throws Exception {
            long a = createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-03-01\",\"amount\":10,\"account\":\"Itaú\",\"description\":\"A\"}").get(0).get("id").asLong();
            long b = createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-03-01\",\"amount\":10,\"account\":\"Itaú\",\"description\":\"B\"}").get(0).get("id").asLong();
            mvc.perform(auth(post("/api/v1/transactions/bulk-update")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"ids\":[" + a + "," + b + "],\"category\":\"Lazer\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.updated").value(2));
            mvc.perform(auth(get("/api/v1/transactions/" + b))).andExpect(jsonPath("$.category").value("Lazer"));
        }
    }

    @Nested
    @DisplayName("Cadastros")
    class Reference {

        @Test
        @DisplayName("meta lista os tipos com rótulo")
        void meta() throws Exception {
            mvc.perform(auth(get("/api/v1/meta")))
                    .andExpect(jsonPath("$.transactionTypes[?(@.value=='INVOICE_PAYMENT')].label").value(contains("Pagamento de Fatura")));
        }

        @Test
        @DisplayName("contas: criar, duplicar (409), renomear em cascata, excluir em uso (409), 404")
        void accounts() throws Exception {
            mvc.perform(auth(post("/api/v1/accounts")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Mercado Pago\",\"type\":\"Banco\"}"))
                    .andExpect(status().isCreated());
            mvc.perform(auth(post("/api/v1/accounts")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Mercado Pago\",\"type\":\"Banco\"}"))
                    .andExpect(status().isConflict());

            createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-03-01\",\"amount\":10,\"account\":\"Mercado Pago\",\"description\":\"Pix\"}");
            mvc.perform(auth(put("/api/v1/accounts/Mercado Pago")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"MP\",\"type\":\"Banco\"}"))
                    .andExpect(status().isOk());
            mvc.perform(auth(get("/api/v1/transactions")).param("account", "MP"))
                    .andExpect(jsonPath("$.totalItems").value(1));

            mvc.perform(auth(delete("/api/v1/accounts/MP"))).andExpect(status().isConflict());
            mvc.perform(auth(delete("/api/v1/accounts/Fantasma"))).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("cartões e categorias listam o que foi semeado")
        void lists() throws Exception {
            mvc.perform(auth(get("/api/v1/cards"))).andExpect(jsonPath("$[*].name", hasItem("Cartão Nubank")));
            mvc.perform(auth(get("/api/v1/categories"))).andExpect(jsonPath("$[*].name", hasItem("Alimentação")));
        }

        @Test
        @DisplayName("cartão com dia inválido: 400")
        void invalidCard() throws Exception {
            mvc.perform(auth(post("/api/v1/cards")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"X\",\"bank\":\"X\",\"closingDay\":0,\"dueDay\":40}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.closingDay").exists())
                    .andExpect(jsonPath("$.errors.dueDay").exists());
        }

        @Test
        @DisplayName("salários: CRUD")
        void salaries() throws Exception {
            JsonNode s = body(mvc.perform(auth(post("/api/v1/salaries")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Salário\",\"day\":5,\"amount\":\"5000.00\",\"account\":\"Itaú\"}"))
                    .andExpect(status().isCreated()).andReturn());
            long id = s.get("id").asLong();
            mvc.perform(auth(put("/api/v1/salaries/" + id)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Salário\",\"day\":6,\"amount\":\"5500\",\"account\":\"Itaú\"}"))
                    .andExpect(jsonPath("$.day").value(6))
                    .andExpect(jsonPath("$.amount").value("5500.00"));
            mvc.perform(auth(delete("/api/v1/salaries/" + id))).andExpect(status().isNoContent());
        }
    }

    @Nested
    @DisplayName("Dashboard, faturas e orçamento")
    class Views {

        @Test
        @DisplayName("dashboard do mês: totais e gastos por categoria (incluindo sem categoria)")
        void dashboard() throws Exception {
            createTransaction("{\"type\":\"INCOME\",\"date\":\"2026-03-05\",\"amount\":1000,\"account\":\"Itaú\",\"description\":\"Salário\"}");
            createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-03-06\",\"amount\":100,\"category\":\"Lazer\",\"account\":\"Itaú\",\"description\":\"Cinema\"}");
            createTransaction("{\"type\":\"CREDIT\",\"date\":\"2026-03-07\",\"amount\":50,\"account\":\"Cartão Nubank\",\"description\":\"Sem cat\"}");

            mvc.perform(auth(get("/api/v1/dashboard")).param("year", "2026").param("month", "3"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.monthTotals.income").value("1000.00"))
                    .andExpect(jsonPath("$.monthTotals.expenses").value("150.00"))
                    .andExpect(jsonPath("$.byCategory[0].category").value("Lazer"))
                    .andExpect(jsonPath("$.byCategory[*].category", hasItem("Sem categoria")))
                    .andExpect(jsonPath("$.daily", hasSize(2)))
                    .andExpect(jsonPath("$.yearByCategory.Lazer", hasSize(12)));

            mvc.perform(auth(get("/api/v1/dashboard")).param("month", "13")).andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("faturas: períodos, detalhe, pagamento e erros")
        void invoices() throws Exception {
            createTransaction("{\"type\":\"CREDIT\",\"date\":\"2026-03-10\",\"amount\":\"200.00\",\"account\":\"Cartão Nubank\",\"description\":\"Mercado\"}");

            mvc.perform(auth(get("/api/v1/cards/Cartão Nubank/invoices")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.periods", hasItem("2026-04")))
                    .andExpect(jsonPath("$.current").isNotEmpty());

            mvc.perform(auth(get("/api/v1/cards/Cartão Nubank/invoices/2026-04")))
                    .andExpect(jsonPath("$.total").value("200.00"))
                    .andExpect(jsonPath("$.dueDate").value("2026-04-05"))
                    .andExpect(jsonPath("$.closingDate").value("2026-03-25"))
                    .andExpect(jsonPath("$.label").value("Abril/2026"))
                    .andExpect(jsonPath("$.transactions", hasSize(1)));

            mvc.perform(auth(post("/api/v1/cards/Cartão Nubank/invoices/2026-04/payments")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"account\":\"Itaú\",\"date\":\"2026-04-05\",\"amount\":\"200.00\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("Paga"))
                    .andExpect(jsonPath("$.remaining").value("0.00"));

            mvc.perform(auth(get("/api/v1/cards/Cartão Nubank/invoices/abril"))).andExpect(status().isBadRequest());
            mvc.perform(auth(get("/api/v1/cards/Fantasma/invoices"))).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("próximos vencimentos: lista faturas a pagar e some depois de paga")
        void upcomingInvoices() throws Exception {
            LocalDate purchase = LocalDate.now();
            createTransaction("{\"type\":\"CREDIT\",\"date\":\"" + purchase + "\",\"amount\":\"80.00\","
                    + "\"account\":\"Cartão Nubank\",\"description\":\"Farmácia\"}");

            MvcResult r = mvc.perform(auth(get("/api/v1/invoices/upcoming")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].card").value("Cartão Nubank"))
                    .andExpect(jsonPath("$[0].remaining").value("80.00"))
                    .andReturn();
            String period = body(r).get(0).get("period").asText();

            mvc.perform(auth(post("/api/v1/cards/Cartão Nubank/invoices/" + period + "/payments"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"account\":\"Itaú\",\"date\":\"" + purchase + "\",\"amount\":\"80.00\"}"))
                    .andExpect(status().isCreated());
            mvc.perform(auth(get("/api/v1/invoices/upcoming"))).andExpect(jsonPath("$", hasSize(0)));
            mvc.perform(auth(get("/api/v1/invoices/upcoming")).param("overdueDays", "-1")).andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("configuração do orçamento: padrão, salvar, usar no cálculo e validar")
        void budgetSettings() throws Exception {
            mvc.perform(auth(get("/api/v1/budget/settings")))
                    .andExpect(jsonPath("$.needsPercent").value(50))
                    .andExpect(jsonPath("$.needsCategories", hasItem("Alimentação")));

            mvc.perform(auth(put("/api/v1/budget/settings")).contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"needsPercent":60,"wantsPercent":20,"investPercent":20,"baseIncome":"2000",
                                     "needsCategories":["Alimentação","Categoria Fantasma"],"wantsCategories":["Lazer"]}"""))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.needsCategories", contains("Alimentação")))   // inexistente descartada
                    .andExpect(jsonPath("$.baseIncome").value("2000.00"));

            mvc.perform(auth(get("/api/v1/budget")))
                    .andExpect(jsonPath("$.needs.percent").value(60))
                    .andExpect(jsonPath("$.needs.ceiling").value("1200.00"))
                    .andExpect(jsonPath("$.wantsCategories", contains("Lazer")));

            mvc.perform(auth(put("/api/v1/budget/settings")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"needsPercent\":60,\"wantsPercent\":30,\"investPercent\":20,\"needsCategories\":[],\"wantsCategories\":[]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail", containsString("somar 100")));

            mvc.perform(auth(put("/api/v1/budget/settings")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"needsPercent\":50,\"wantsPercent\":30,\"investPercent\":20,\"needsCategories\":[\"Lazer\"],\"wantsCategories\":[\"Lazer\"]}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("renomear categoria atualiza a configuração do orçamento; excluir remove")
        void budgetSettingsFollowCategoryChanges() throws Exception {
            mvc.perform(auth(post("/api/v1/categories")).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Viagem\"}"))
                    .andExpect(status().isCreated());
            mvc.perform(auth(put("/api/v1/budget/settings")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"needsPercent\":50,\"wantsPercent\":30,\"investPercent\":20,\"needsCategories\":[\"Alimentação\"],\"wantsCategories\":[\"Viagem\"]}"))
                    .andExpect(status().isOk());

            mvc.perform(auth(put("/api/v1/categories/Viagem")).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Viagens\"}"))
                    .andExpect(status().isOk());
            mvc.perform(auth(get("/api/v1/budget/settings"))).andExpect(jsonPath("$.wantsCategories", contains("Viagens")));

            mvc.perform(auth(delete("/api/v1/categories/Viagens"))).andExpect(status().isNoContent());
            mvc.perform(auth(get("/api/v1/budget/settings"))).andExpect(jsonPath("$.wantsCategories", hasSize(0)));
        }

        @Test
        @DisplayName("orçamento 50/30/20 e validação das porcentagens")
        void budget() throws Exception {
            YearMonth now = YearMonth.from(LocalDate.now());
            mvc.perform(auth(get("/api/v1/budget")).param("baseIncome", "1000"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.year").value(now.getYear()))
                    .andExpect(jsonPath("$.needs.ceiling").value("500.00"))
                    .andExpect(jsonPath("$.wants.percent").value(30));
            mvc.perform(auth(get("/api/v1/budget")).param("needsPercent", "90"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("Importação e backup")
    class Imports {

        @Test
        @DisplayName("prévia → confirmação; a mesma prévia não pode ser confirmada duas vezes")
        void previewAndConfirm() throws Exception {
            JsonNode preview = body(mvc.perform(auth(multipart("/api/v1/imports")
                            .file(new MockMultipartFile("file", "extrato.ofx", "application/x-ofx", fixture("itau-conta.ofx"))))
                            .param("account", "Itaú"))
                    .andExpect(status().isCreated()).andReturn());
            assertThat(preview.get("rows")).hasSize(5);
            assertThat(preview.get("format").asText()).startsWith("OFX");
            String id = preview.get("id").asText();

            mvc.perform(auth(get("/api/v1/imports/" + id))).andExpect(status().isOk());

            // Importa tudo, mas marca a aplicação como "não importar"
            int aplicacao = -1;
            for (JsonNode row : preview.get("rows")) {
                if (row.get("description").asText().startsWith("APLICACAO")) aplicacao = row.get("index").asInt();
            }
            mvc.perform(auth(post("/api/v1/imports/" + id + "/confirm")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"include\":[0,1,2,3,4],\"types\":{\"" + aplicacao + "\":\"IGNORE\"}}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.imported").value(4));

            mvc.perform(auth(post("/api/v1/imports/" + id + "/confirm")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"include\":[0]}"))
                    .andExpect(status().isNotFound());

            mvc.perform(auth(get("/api/v1/transactions")).param("account", "Itaú").param("q", "salario"))
                    .andExpect(jsonPath("$.items[0].imported").value(true));
        }

        @Test
        @DisplayName("arquivo ilegível: 422 com a mensagem do leitor")
        void unreadable() throws Exception {
            mvc.perform(auth(multipart("/api/v1/imports")
                            .file(new MockMultipartFile("file", "x.csv", "text/csv", "foo,bar\n1,2\n".getBytes())))
                            .param("account", "Itaú"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.detail", containsString("colunas")));
        }

        @Test
        @DisplayName("restaurar backup: importa, e restaurar de novo não duplica")
        void restoreBackup() throws Exception {
            String csv = "data,descricao,valor,tipo,categoria,conta,parcela\n"
                    + "2026-02-01,Mercado,120.50,DEBIT,Alimentação,Itaú,Única\n"
                    + "2026-02-02,Salário,5000.00,INCOME,,Itaú,Única\n"
                    + "linha quebrada\n";
            var file = new MockMultipartFile("file", "backup.csv", "text/csv", csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            mvc.perform(auth(multipart("/api/v1/backup/restore").file(file)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.imported").value(2))
                    .andExpect(jsonPath("$.skipped").value(0));
            mvc.perform(auth(multipart("/api/v1/backup/restore").file(file)))
                    .andExpect(jsonPath("$.imported").value(0))
                    .andExpect(jsonPath("$.skipped").value(2));
            mvc.perform(auth(multipart("/api/v1/backup/restore")
                            .file(new MockMultipartFile("file", "x.csv", "text/csv", "nada\n".getBytes()))))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        @DisplayName("backup em CSV")
        void export() throws Exception {
            createTransaction("{\"type\":\"DEBIT\",\"date\":\"2026-03-01\",\"amount\":10,\"account\":\"Itaú\",\"description\":\"Café\"}");
            mvc.perform(auth(get("/api/v1/export")))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("yipe_backup_")))
                    .andExpect(content().string(startsWith("data,descricao,valor")));
        }
    }

    @Test
    @DisplayName("documentação OpenAPI lista as rotas /api/v1")
    void openApi() throws Exception {
        // A documentação fica atrás do login das telas (sessão); aqui usamos um usuário simulado.
        mvc.perform(get("/v3/api-docs").with(org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.user("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/transactions']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearer").exists());
    }

    @Test
    @DisplayName("frontend/src/api/openapi.json está em dia com a API (senão: rode make api-types)")
    void committedSpecIsUpToDate() throws Exception {
        java.nio.file.Path committed = java.nio.file.Path.of("..", "frontend", "src", "api", "openapi.json");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.exists(committed),
                "frontend/ não está presente neste checkout");

        MvcResult r = mvc.perform(get("/v3/api-docs").with(org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.user("admin")))
                .andExpect(status().isOk()).andReturn();
        JsonNode actual = body(r);
        JsonNode expected = json.readTree(committed.toFile());
        // O endereço do servidor muda conforme a porta usada para gerar; o resto tem que ser igual.
        ((com.fasterxml.jackson.databind.node.ObjectNode) actual).remove("servers");
        ((com.fasterxml.jackson.databind.node.ObjectNode) expected).remove("servers");
        if (!actual.equals(expected)) {
            java.nio.file.Path dump = java.nio.file.Path.of("target", "openapi-actual.json");
            java.nio.file.Files.writeString(dump, json.writerWithDefaultPrettyPrinter().writeValueAsString(actual));
        }
        assertThat(actual)
                .withFailMessage("A API mudou e frontend/src/api/openapi.json está desatualizado. Rode: make api-types"
                        + " (especificação atual gravada em backend/target/openapi-actual.json)")
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("frontend novo: rotas do app em /app devolvem o index.html, sem exigir login de sessão")
    void spaRoutesForwardToIndex() throws Exception {
        mvc.perform(get("/app/extrato"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/app/index.html"));
        mvc.perform(get("/app"))
                .andExpect(forwardedUrl("/app/index.html"));
        // Arquivos (com ponto) não são capturados pela rota do app
        mvc.perform(get("/app/assets/nao-existe.js")).andExpect(status().isNotFound());
    }
}

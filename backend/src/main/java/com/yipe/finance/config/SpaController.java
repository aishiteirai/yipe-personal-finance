package com.yipe.finance.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Frontend novo (React) servido em /app. As rotas do app (/app/extrato, /app/faturas/...) não são arquivos:
 * devolvemos o index.html e o roteador do React decide a tela. Caminhos com ponto (/app/assets/x.js)
 * não casam aqui e vão para os arquivos estáticos.
 */
@Controller
public class SpaController {

    @GetMapping({"/app", "/app/", "/app/{a:[^.]*}", "/app/{a:[^.]*}/{b:[^.]*}", "/app/{a:[^.]*}/{b:[^.]*}/{c:[^.]*}"})
    public String app() {
        return "forward:/app/index.html";
    }
}

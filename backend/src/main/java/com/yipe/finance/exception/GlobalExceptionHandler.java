package com.yipe.finance.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.json.MappingJackson2JsonView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    public ModelAndView handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return errorView(404, ex.getMessage(), request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ModelAndView handleNoResource(NoResourceFoundException ex, HttpServletRequest request) {
        return errorView(404, "Página não encontrada.", request);
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView handleGeneric(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error processing {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        return errorView(500, "Ocorreu um erro inesperado.", request);
    }

    private ModelAndView errorView(int status, String message, HttpServletRequest request) {
        if (request.getRequestURI().startsWith("/api/")) {
            // Rotas inexistentes da API não passam pelo ApiExceptionHandler (não há controller): responde JSON.
            MappingJackson2JsonView json = new MappingJackson2JsonView();
            json.setContentType("application/problem+json");
            json.setExtractValueFromSingleKeyModel(true);
            ModelAndView mv = new ModelAndView(json, "problem", java.util.Map.of(
                    "type", "about:blank",
                    "title", HttpStatus.valueOf(status).getReasonPhrase(),
                    "status", status,
                    "detail", message));
            mv.setStatus(HttpStatus.valueOf(status));
            return mv;
        }
        ModelAndView mv = new ModelAndView("error");
        mv.setStatus(HttpStatus.valueOf(status));
        mv.addObject("status", status);
        mv.addObject("message", message);
        mv.addObject("path", request.getRequestURI());
        mv.addObject("timestamp", LocalDateTime.now());
        return mv;
    }
}

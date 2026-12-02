package com.yipe.finance.importer;

/** O arquivo não é um extrato que o YIPE saiba ler. A mensagem é mostrada ao usuário. */
public class StatementFormatException extends RuntimeException {
    public StatementFormatException(String message) { super(message); }
}

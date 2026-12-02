package com.yipe.finance.importer;

import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** Ponto de entrada: recebe os bytes do arquivo, descobre a codificação e o formato (OFX ou CSV) e lê. */
@Component
public class StatementReader {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    public ParsedStatement read(byte[] bytes, String filename) {
        if (bytes == null || bytes.length == 0) {
            throw new StatementFormatException("O arquivo está vazio.");
        }
        String content = decode(bytes);
        String name = filename == null ? "" : filename.toLowerCase();

        if (name.endsWith(".ofx") || name.endsWith(".qfx") || OfxParser.looksLikeOfx(content)) {
            return new OfxParser().parse(content);
        }
        if (name.endsWith(".xlsx") || name.endsWith(".xls") || name.endsWith(".pdf")) {
            throw new StatementFormatException("Arquivos " + name.substring(name.lastIndexOf('.'))
                    + " ainda não são suportados. Exporte o extrato em OFX ou CSV.");
        }
        return new CsvStatementParser().parse(content);
    }

    /** UTF-8 quando válido; senão Windows-1252 (padrão de muitos OFX brasileiros: "CHARSET:1252"). */
    static String decode(byte[] bytes) {
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            text = new String(bytes, WINDOWS_1252);
        }
        return text.startsWith("﻿") ? text.substring(1) : text;
    }
}

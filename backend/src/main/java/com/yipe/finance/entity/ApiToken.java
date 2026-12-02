package com.yipe.finance.entity;

import jakarta.persistence.*;

import java.time.Instant;

/** Token de acesso de um aparelho à API. Só o hash é persistido. */
@Entity
@Table(name = "api_tokens")
public class ApiToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "token_hash", length = 64, nullable = false, unique = true)
    private String tokenHash;

    @Column(name = "usuario", length = 100, nullable = false)
    private String usuario;

    @Column(name = "credencial", length = 100, nullable = false)
    private String credencial;

    @Column(name = "dispositivo", length = 100)
    private String dispositivo;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "ultimo_uso", nullable = false)
    private Instant ultimoUso;

    public ApiToken() {}

    public ApiToken(String tokenHash, String usuario, String credencial, String dispositivo, Instant agora) {
        this.tokenHash = tokenHash;
        this.usuario = usuario;
        this.credencial = credencial;
        this.dispositivo = dispositivo;
        this.criadoEm = agora;
        this.ultimoUso = agora;
    }

    public Long getId() { return id; }
    public String getTokenHash() { return tokenHash; }
    public String getUsuario() { return usuario; }
    public String getCredencial() { return credencial; }
    public String getDispositivo() { return dispositivo; }
    public Instant getCriadoEm() { return criadoEm; }
    public Instant getUltimoUso() { return ultimoUso; }
    public void setUltimoUso(Instant ultimoUso) { this.ultimoUso = ultimoUso; }
}

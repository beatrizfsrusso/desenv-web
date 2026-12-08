package com.fysikos.model;

/**
 * Cartao salvo para o checkout. Guarda apenas o que identifica o cartao para o usuario
 * (bandeira, ultimos digitos, titular e validade): o numero completo e o codigo de seguranca
 * nunca saem do formulario do front.
 */
public class Cartao {

    private int id;
    private int usuarioId;
    private String bandeira;
    private String ultimosDigitos;
    private String titular;
    private String validade;

    public Cartao() {
    }

    public Cartao(int id, int usuarioId, String bandeira, String ultimosDigitos, String titular, String validade) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.bandeira = bandeira;
        this.ultimosDigitos = ultimosDigitos;
        this.titular = titular;
        this.validade = validade;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getUsuarioId() {
        return usuarioId;
    }

    public void setUsuarioId(int usuarioId) {
        this.usuarioId = usuarioId;
    }

    public String getBandeira() {
        return bandeira;
    }

    public void setBandeira(String bandeira) {
        this.bandeira = bandeira;
    }

    public String getUltimosDigitos() {
        return ultimosDigitos;
    }

    public void setUltimosDigitos(String ultimosDigitos) {
        this.ultimosDigitos = ultimosDigitos;
    }

    public String getTitular() {
        return titular;
    }

    public void setTitular(String titular) {
        this.titular = titular;
    }

    public String getValidade() {
        return validade;
    }

    public void setValidade(String validade) {
        this.validade = validade;
    }
}

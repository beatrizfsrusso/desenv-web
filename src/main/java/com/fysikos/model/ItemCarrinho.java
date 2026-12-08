package com.fysikos.model;

import java.math.BigDecimal;

/**
 * Uma linha do carrinho (tabela produto_carrinho). A linha e uma VARIANTE (um volume
 * do produto), nao o produto: e por varianteId que o front mexe na sacola.
 *
 * O nome, o preco e o estoque vem do produto/variante no momento da consulta, para o
 * front nao precisar de outra chamada. `selecionado` e a marcacao da sacola: so os itens
 * marcados entram no checkout.
 */
public class ItemCarrinho {

    private int varianteId;
    private int produtoId;
    private String nome;
    private String volume;
    private int quantidade;
    private BigDecimal precoUnitario;
    private int estoque;
    private boolean selecionado;

    public ItemCarrinho() {
    }

    public ItemCarrinho(int varianteId, int produtoId, String nome, String volume, int quantidade,
                        BigDecimal precoUnitario, int estoque, boolean selecionado) {
        this.varianteId = varianteId;
        this.produtoId = produtoId;
        this.nome = nome;
        this.volume = volume;
        this.quantidade = quantidade;
        this.precoUnitario = precoUnitario;
        this.estoque = estoque;
        this.selecionado = selecionado;
    }

    public int getVarianteId() {
        return varianteId;
    }

    public void setVarianteId(int varianteId) {
        this.varianteId = varianteId;
    }

    public int getProdutoId() {
        return produtoId;
    }

    public void setProdutoId(int produtoId) {
        this.produtoId = produtoId;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getVolume() {
        return volume;
    }

    public void setVolume(String volume) {
        this.volume = volume;
    }

    public int getQuantidade() {
        return quantidade;
    }

    public void setQuantidade(int quantidade) {
        this.quantidade = quantidade;
    }

    public BigDecimal getPrecoUnitario() {
        return precoUnitario;
    }

    public void setPrecoUnitario(BigDecimal precoUnitario) {
        this.precoUnitario = precoUnitario;
    }

    /** Estoque da variante, para o front sinalizar item acima do disponivel. */
    public int getEstoque() {
        return estoque;
    }

    public void setEstoque(int estoque) {
        this.estoque = estoque;
    }

    public boolean isSelecionado() {
        return selecionado;
    }

    public void setSelecionado(boolean selecionado) {
        this.selecionado = selecionado;
    }

    /** Calculado, nao vem do banco. */
    public BigDecimal getSubtotal() {
        if (precoUnitario == null) {
            return BigDecimal.ZERO;
        }
        return precoUnitario.multiply(BigDecimal.valueOf(quantidade));
    }
}

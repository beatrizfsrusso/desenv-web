package com.fysikos.model;

import java.math.BigDecimal;

/**
 * Uma variante (volume) de um produto: preco, preco promocional, SKU e estoque
 * proprios. Espelha a tabela produto_variante.
 */
public class ProdutoVariante {

    private int id;
    private int produtoId;
    private String volume;
    private BigDecimal preco;
    private BigDecimal precoPromocional;
    private String sku;
    private int quantidadeEstoque;

    public ProdutoVariante() {
    }

    public ProdutoVariante(int id, int produtoId, String volume, BigDecimal preco,
                           BigDecimal precoPromocional, String sku, int quantidadeEstoque) {
        this.id = id;
        this.produtoId = produtoId;
        this.volume = volume;
        this.preco = preco;
        this.precoPromocional = precoPromocional;
        this.sku = sku;
        this.quantidadeEstoque = quantidadeEstoque;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getProdutoId() {
        return produtoId;
    }

    public void setProdutoId(int produtoId) {
        this.produtoId = produtoId;
    }

    public String getVolume() {
        return volume;
    }

    public void setVolume(String volume) {
        this.volume = volume;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public void setPreco(BigDecimal preco) {
        this.preco = preco;
    }

    public BigDecimal getPrecoPromocional() {
        return precoPromocional;
    }

    public void setPrecoPromocional(BigDecimal precoPromocional) {
        this.precoPromocional = precoPromocional;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public int getQuantidadeEstoque() {
        return quantidadeEstoque;
    }

    public void setQuantidadeEstoque(int quantidadeEstoque) {
        this.quantidadeEstoque = quantidadeEstoque;
    }
}

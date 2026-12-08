package com.fysikos.model;

import java.math.BigDecimal;

/**
 * Uma linha do pedido (tabela produto_pedido). preco_unitario e congelado no
 * momento da compra: se a variante mudar de preco depois, o pedido nao muda.
 *
 * A linha e uma VARIANTE, como no carrinho; `produtoId` fica aqui para o front
 * linkar o item de volta para a pagina do produto e `volume` para exibir o
 * tamanho comprado.
 */
public class ItemPedido {

    private int varianteId;
    private int produtoId;
    private String nome;
    private String volume;
    private String sku;
    private int quantidade;
    private BigDecimal precoUnitario;

    public ItemPedido() {
    }

    public ItemPedido(int varianteId, int produtoId, String nome, String volume, int quantidade,
                      BigDecimal precoUnitario) {
        this.varianteId = varianteId;
        this.produtoId = produtoId;
        this.nome = nome;
        this.volume = volume;
        this.quantidade = quantidade;
        this.precoUnitario = precoUnitario;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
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

    /** Calculado, nao vem do banco. */
    public BigDecimal getSubtotal() {
        if (precoUnitario == null) {
            return BigDecimal.ZERO;
        }
        return precoUnitario.multiply(BigDecimal.valueOf(quantidade));
    }
}

package com.fysikos.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Carrinho de um usuario (tabela carrinho). Cada usuario tem no maximo um,
 * garantido pelo UNIQUE em carrinho.usuario_id.
 *
 * O cupom escolhido na sacola vive na propria linha do carrinho (cupom_id) e o
 * desconto/frete sao calculados sobre os itens MARCADOS, que sao os que o
 * checkout compra. Quem preenche e o {@code CarrinhoService}, para que a sacola
 * na tela e o checkout real usem sempre as mesmas regras.
 */
public class Carrinho {

    private int id;
    private int usuarioId;
    private List<ItemCarrinho> itens = new ArrayList<>();
    private Cupom cupom;
    private BigDecimal desconto = BigDecimal.ZERO;
    private BigDecimal frete = BigDecimal.ZERO;

    public Carrinho() {
    }

    public Carrinho(int id, int usuarioId) {
        this.id = id;
        this.usuarioId = usuarioId;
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

    public List<ItemCarrinho> getItens() {
        return itens;
    }

    public void setItens(List<ItemCarrinho> itens) {
        this.itens = itens;
    }

    public Cupom getCupom() {
        return cupom;
    }

    public void setCupom(Cupom cupom) {
        this.cupom = cupom;
    }

    public BigDecimal getDesconto() {
        return desconto;
    }

    public void setDesconto(BigDecimal desconto) {
        this.desconto = desconto;
    }

    public BigDecimal getFrete() {
        return frete;
    }

    public void setFrete(BigDecimal frete) {
        this.frete = frete;
    }

    /** So os itens marcados na sacola: e o que o checkout compra. */
    public List<ItemCarrinho> getItensSelecionados() {
        return itens.stream().filter(ItemCarrinho::isSelecionado).toList();
    }

    /** Soma dos subtotais marcados. Calculado, nao vem do banco. */
    public BigDecimal getSubtotal() {
        return getItensSelecionados().stream()
                .map(ItemCarrinho::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Subtotal + frete - desconto, sem passar de zero. Calculado, nao vem do banco. */
    public BigDecimal getTotal() {
        BigDecimal total = getSubtotal().add(frete).subtract(desconto);
        return total.signum() < 0 ? BigDecimal.ZERO : total;
    }
}

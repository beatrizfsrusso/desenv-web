package com.fysikos.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Pedido fechado (tabela pedido). Nasce no checkout: no cartao ja entra PAGO
 * com um pagamento APROVADO simulado; no PIX entra AGUARDANDO_PAGAMENTO com o
 * pagamento PENDENTE e um codigo copia-e-cola, ate a confirmacao
 * (POST /api/pedidos/{id}/pagamento).
 *
 * clienteNome/clienteEmail vem do join com usuario, cupomCodigo do join com
 * uso_cupom -> cupom e previsaoEntrega e calculada na leitura (data do pedido
 * mais o prazo de entrega da loja); nenhum deles e coluna da tabela.
 */
public class Pedido {

    private int id;
    private int usuarioId;
    private int enderecoId;
    private LocalDateTime dataHora;
    private String status;
    private String codigoRastreio;
    private BigDecimal valorFrete;
    private BigDecimal desconto;
    private BigDecimal valorTotal;
    private String clienteNome;
    private String clienteEmail;
    private String cupomCodigo;
    private LocalDate previsaoEntrega;
    private Endereco endereco;
    private List<ItemPedido> itens = new ArrayList<>();
    private Pagamento pagamento;
    private List<PedidoEvento> eventos = new ArrayList<>();

    public Pedido() {
    }

    public Pedido(int id, int usuarioId, int enderecoId, LocalDateTime dataHora, String status,
                  BigDecimal valorFrete, BigDecimal desconto, BigDecimal valorTotal) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.enderecoId = enderecoId;
        this.dataHora = dataHora;
        this.status = status;
        this.valorFrete = valorFrete;
        this.desconto = desconto;
        this.valorTotal = valorTotal;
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

    public int getEnderecoId() {
        return enderecoId;
    }

    public void setEnderecoId(int enderecoId) {
        this.enderecoId = enderecoId;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    public void setDataHora(LocalDateTime dataHora) {
        this.dataHora = dataHora;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCodigoRastreio() {
        return codigoRastreio;
    }

    public void setCodigoRastreio(String codigoRastreio) {
        this.codigoRastreio = codigoRastreio;
    }

    public BigDecimal getValorFrete() {
        return valorFrete;
    }

    public void setValorFrete(BigDecimal valorFrete) {
        this.valorFrete = valorFrete;
    }

    public BigDecimal getDesconto() {
        return desconto;
    }

    public void setDesconto(BigDecimal desconto) {
        this.desconto = desconto;
    }

    public BigDecimal getValorTotal() {
        return valorTotal;
    }

    public void setValorTotal(BigDecimal valorTotal) {
        this.valorTotal = valorTotal;
    }

    public String getClienteNome() {
        return clienteNome;
    }

    public void setClienteNome(String clienteNome) {
        this.clienteNome = clienteNome;
    }

    public String getClienteEmail() {
        return clienteEmail;
    }

    public void setClienteEmail(String clienteEmail) {
        this.clienteEmail = clienteEmail;
    }

    public String getCupomCodigo() {
        return cupomCodigo;
    }

    public void setCupomCodigo(String cupomCodigo) {
        this.cupomCodigo = cupomCodigo;
    }

    public LocalDate getPrevisaoEntrega() {
        return previsaoEntrega;
    }

    public void setPrevisaoEntrega(LocalDate previsaoEntrega) {
        this.previsaoEntrega = previsaoEntrega;
    }

    public Endereco getEndereco() {
        return endereco;
    }

    public void setEndereco(Endereco endereco) {
        this.endereco = endereco;
    }

    public List<ItemPedido> getItens() {
        return itens;
    }

    public void setItens(List<ItemPedido> itens) {
        this.itens = itens;
    }

    public Pagamento getPagamento() {
        return pagamento;
    }

    public void setPagamento(Pagamento pagamento) {
        this.pagamento = pagamento;
    }

    public List<PedidoEvento> getEventos() {
        return eventos;
    }

    public void setEventos(List<PedidoEvento> eventos) {
        this.eventos = eventos;
    }
}

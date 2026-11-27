package com.fysikos.model;

import java.time.LocalDateTime;

/**
 * Um passo da timeline de rastreio de um pedido (a tela "Meus pedidos" do front
 * monta os passos a partir destes registros). Espelha a tabela pedido_evento.
 */
public class PedidoEvento {

    private int id;
    private int pedidoId;
    /** 'done' | 'current' | 'pending' — o marcador visual da timeline. */
    private String etapa;
    private String titulo;
    private String local;
    private LocalDateTime data;

    public PedidoEvento() {
    }

    public PedidoEvento(int id, int pedidoId, String etapa, String titulo, String local, LocalDateTime data) {
        this.id = id;
        this.pedidoId = pedidoId;
        this.etapa = etapa;
        this.titulo = titulo;
        this.local = local;
        this.data = data;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getPedidoId() {
        return pedidoId;
    }

    public void setPedidoId(int pedidoId) {
        this.pedidoId = pedidoId;
    }

    public String getEtapa() {
        return etapa;
    }

    public void setEtapa(String etapa) {
        this.etapa = etapa;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getLocal() {
        return local;
    }

    public void setLocal(String local) {
        this.local = local;
    }

    public LocalDateTime getData() {
        return data;
    }

    public void setData(LocalDateTime data) {
        this.data = data;
    }
}

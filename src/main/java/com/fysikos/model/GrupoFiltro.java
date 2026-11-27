package com.fysikos.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Grupo de filtro por caracteristica (area de aplicacao, tipo de pele, tipo de
 * cabelo...). Espelha a tabela grupo_filtro e carrega as suas opcoes.
 */
public class GrupoFiltro {

    private int id;
    private String nome;
    private List<OpcaoFiltro> opcoes = new ArrayList<>();

    public GrupoFiltro() {
    }

    public GrupoFiltro(int id, String nome) {
        this.id = id;
        this.nome = nome;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public List<OpcaoFiltro> getOpcoes() {
        return opcoes;
    }

    public void setOpcoes(List<OpcaoFiltro> opcoes) {
        this.opcoes = opcoes;
    }
}

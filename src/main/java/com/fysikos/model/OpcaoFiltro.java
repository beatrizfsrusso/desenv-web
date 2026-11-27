package com.fysikos.model;

/**
 * Opcao de um grupo de filtro (ex.: "Rosto" no grupo "Area de aplicacao").
 * Espelha a tabela opcao_filtro.
 */
public class OpcaoFiltro {

    private int id;
    private int grupoId;
    private String label;

    public OpcaoFiltro() {
    }

    public OpcaoFiltro(int id, int grupoId, String label) {
        this.id = id;
        this.grupoId = grupoId;
        this.label = label;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getGrupoId() {
        return grupoId;
    }

    public void setGrupoId(int grupoId) {
        this.grupoId = grupoId;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }
}

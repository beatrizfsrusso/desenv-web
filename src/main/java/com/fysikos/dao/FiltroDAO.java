package com.fysikos.dao;

import com.fysikos.model.GrupoFiltro;
import com.fysikos.model.OpcaoFiltro;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Acesso aos grupos de filtro e suas opcoes (grupo_filtro e opcao_filtro).
 */
public class FiltroDAO {

    public List<GrupoFiltro> obterTodos() {
        List<GrupoFiltro> grupos = new ArrayList<>();
        String sql = "SELECT id, nome FROM grupo_filtro ORDER BY id";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                GrupoFiltro grupo = new GrupoFiltro(rs.getInt("id"), rs.getString("nome"));
                grupo.setOpcoes(carregarOpcoes(conn, grupo.getId()));
                grupos.add(grupo);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter grupos de filtro", e);
        }

        return grupos;
    }

    public GrupoFiltro inserirGrupo(String nome) {
        String sql = "INSERT INTO grupo_filtro (nome) VALUES (?)";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            stmt.setString(1, nome);
            stmt.executeUpdate();

            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    return new GrupoFiltro(rs.getInt(1), nome);
                }
            }
            throw new RuntimeException("Nao foi possivel criar o grupo de filtro");
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao criar grupo de filtro", e);
        }
    }

    public boolean atualizarGrupo(int id, String nome) {
        String sql = "UPDATE grupo_filtro SET nome = ? WHERE id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, nome);
            stmt.setInt(2, id);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao atualizar grupo de filtro", e);
        }
    }

    public boolean removerGrupo(int id) {
        String sql = "DELETE FROM grupo_filtro WHERE id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover grupo de filtro", e);
        }
    }

    public OpcaoFiltro inserirOpcao(int grupoId, String label) {
        String sql = "INSERT INTO opcao_filtro (grupo_id, label) VALUES (?, ?)";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            stmt.setInt(1, grupoId);
            stmt.setString(2, label);
            stmt.executeUpdate();

            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    return new OpcaoFiltro(rs.getInt(1), grupoId, label);
                }
            }
            throw new RuntimeException("Nao foi possivel criar a opcao de filtro");
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao criar opcao de filtro", e);
        }
    }

    public boolean removerOpcao(int opcaoId) {
        String sql = "DELETE FROM opcao_filtro WHERE id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, opcaoId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover opcao de filtro", e);
        }
    }

    private List<OpcaoFiltro> carregarOpcoes(Connection conn, int grupoId) throws SQLException {
        List<OpcaoFiltro> opcoes = new ArrayList<>();
        String sql = "SELECT id, grupo_id, label FROM opcao_filtro WHERE grupo_id = ? ORDER BY id";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, grupoId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    opcoes.add(new OpcaoFiltro(
                            rs.getInt("id"),
                            rs.getInt("grupo_id"),
                            rs.getString("label")
                    ));
                }
            }
        }
        return opcoes;
    }
}

package com.fysikos.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Acesso a tabela favorito (produto favoritado por um usuario).
 */
public class FavoritoDAO {

    public List<Integer> obterProdutoIds(int usuarioId) {
        List<Integer> ids = new ArrayList<>();
        String sql = "SELECT produto_id FROM favorito WHERE usuario_id = ? ORDER BY produto_id";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, usuarioId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt("produto_id"));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter favoritos", e);
        }

        return ids;
    }

    /** Idempotente: favoritar de novo o mesmo produto nao gera erro nem duplica. */
    public void adicionar(int usuarioId, int produtoId) {
        String sql = "INSERT INTO favorito (usuario_id, produto_id) VALUES (?, ?) ON CONFLICT DO NOTHING";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, usuarioId);
            stmt.setInt(2, produtoId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao favoritar produto", e);
        }
    }

    public boolean remover(int usuarioId, int produtoId) {
        String sql = "DELETE FROM favorito WHERE usuario_id = ? AND produto_id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, usuarioId);
            stmt.setInt(2, produtoId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao desfavoritar produto", e);
        }
    }
}

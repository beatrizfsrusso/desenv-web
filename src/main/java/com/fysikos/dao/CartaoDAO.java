package com.fysikos.dao;

import com.fysikos.model.Cartao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class CartaoDAO {

    private static final String SELECT_BASE =
            "SELECT id, usuario_id, bandeira, ultimos_digitos, titular, validade FROM cartao";

    /** Cartoes do usuario logado, do mais novo para o mais antigo. */
    public List<Cartao> obterPorUsuario(int usuarioId) {
        List<Cartao> cartoes = new ArrayList<>();
        String sql = SELECT_BASE + " WHERE usuario_id = ? ORDER BY id";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, usuarioId);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    cartoes.add(mapear(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter cartoes do usuario", e);
        }

        return cartoes;
    }

    public Cartao obterPorId(int id) {
        String sql = SELECT_BASE + " WHERE id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter cartao", e);
        }
    }

    public Cartao inserir(Cartao cartao) {
        String sql = "INSERT INTO cartao (usuario_id, bandeira, ultimos_digitos, titular, validade) " +
                "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            stmt.setInt(1, cartao.getUsuarioId());
            stmt.setString(2, cartao.getBandeira());
            stmt.setString(3, cartao.getUltimosDigitos());
            stmt.setString(4, cartao.getTitular());
            stmt.setString(5, cartao.getValidade());
            stmt.executeUpdate();

            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    cartao.setId(rs.getInt(1));
                }
            }
            return cartao;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao inserir cartao", e);
        }
    }

    public boolean remover(int id) {
        String sql = "DELETE FROM cartao WHERE id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover cartao", e);
        }
    }

    private Cartao mapear(ResultSet rs) throws SQLException {
        return new Cartao(
                rs.getInt("id"),
                rs.getInt("usuario_id"),
                rs.getString("bandeira"),
                rs.getString("ultimos_digitos"),
                rs.getString("titular"),
                rs.getString("validade")
        );
    }
}

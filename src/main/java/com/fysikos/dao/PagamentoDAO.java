package com.fysikos.dao;

import com.fysikos.model.Pagamento;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;

/**
 * Acesso a tabela pagamento.
 *
 * Nao ha integracao com gateway: o CheckoutService grava o pagamento ja como
 * APROVADO (cartao) ou PENDENTE com o codigo PIX, que a tela confirma depois.
 */
public class PagamentoDAO {

    private static final String COLUNAS =
            "id, pedido_id, metodo, status, valor, parcelas, pix_codigo, pix_expira_em, data_pagamento";

    public Pagamento inserir(Connection conn, Pagamento pagamento) throws SQLException {
        String sql = "INSERT INTO pagamento (pedido_id, metodo, status, valor, parcelas, pix_codigo, " +
                "pix_expira_em, data_pagamento) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setInt(1, pagamento.getPedidoId());
            stmt.setString(2, pagamento.getMetodo());
            stmt.setString(3, pagamento.getStatus());
            stmt.setBigDecimal(4, pagamento.getValor());
            stmt.setInt(5, pagamento.getParcelas());
            stmt.setString(6, pagamento.getPixCodigo());
            if (pagamento.getExpiraEm() == null) {
                stmt.setNull(7, Types.TIMESTAMP);
            } else {
                stmt.setTimestamp(7, Timestamp.valueOf(pagamento.getExpiraEm()));
            }
            stmt.setTimestamp(8, Timestamp.valueOf(pagamento.getDataPagamento()));
            stmt.executeUpdate();

            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    pagamento.setId(rs.getInt(1));
                }
            }
        }
        return pagamento;
    }

    /** Renova o codigo PIX (POST /api/pedidos/{id}/pix) e/ou confirma o pagamento. */
    public boolean atualizar(Connection conn, Pagamento pagamento) throws SQLException {
        String sql = "UPDATE pagamento SET status = ?, pix_codigo = ?, pix_expira_em = ?, " +
                "data_pagamento = ? WHERE id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, pagamento.getStatus());
            stmt.setString(2, pagamento.getPixCodigo());
            if (pagamento.getExpiraEm() == null) {
                stmt.setNull(3, Types.TIMESTAMP);
            } else {
                stmt.setTimestamp(3, Timestamp.valueOf(pagamento.getExpiraEm()));
            }
            stmt.setTimestamp(4, Timestamp.valueOf(pagamento.getDataPagamento()));
            stmt.setInt(5, pagamento.getId());
            return stmt.executeUpdate() > 0;
        }
    }

    public Pagamento obterPorPedido(int pedidoId) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            return obterPorPedido(conn, pedidoId);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter pagamento do pedido", e);
        }
    }

    public Pagamento obterPorPedido(Connection conn, int pedidoId) throws SQLException {
        String sql = "SELECT " + COLUNAS + " FROM pagamento WHERE pedido_id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, pedidoId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return mapear(rs);
            }
        }
    }

    private Pagamento mapear(ResultSet rs) throws SQLException {
        Pagamento pagamento = new Pagamento(
                rs.getInt("id"),
                rs.getInt("pedido_id"),
                rs.getString("metodo"),
                rs.getString("status"),
                rs.getBigDecimal("valor"),
                rs.getTimestamp("data_pagamento").toLocalDateTime()
        );
        pagamento.setParcelas(rs.getInt("parcelas"));
        pagamento.setPixCodigo(rs.getString("pix_codigo"));
        Timestamp expiraEm = rs.getTimestamp("pix_expira_em");
        pagamento.setExpiraEm(expiraEm == null ? null : expiraEm.toLocalDateTime());
        return pagamento;
    }
}

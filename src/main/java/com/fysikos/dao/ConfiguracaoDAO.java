package com.fysikos.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tabela chave/valor da loja. O front busca tudo de uma vez (GET /api/configuracao) e usa
 * as chaves direto (contatos do rodape, frete gratis, prazo de entrega, parcelamento,
 * validade do PIX, textos institucionais).
 */
public class ConfiguracaoDAO {

    /** Todas as chaves em um mapa, na ordem em que estao na tabela. */
    public Map<String, String> obterTodas() {
        Map<String, String> valores = new LinkedHashMap<>();
        String sql = "SELECT chave, valor FROM configuracao ORDER BY chave";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                valores.put(rs.getString("chave"), rs.getString("valor"));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter configuracao", e);
        }

        return valores;
    }

    /** Usado junto com a conexao da transacao de checkout (prazo do PIX, prazo de entrega). */
    public Map<String, String> obterTodas(Connection conn) throws SQLException {
        Map<String, String> valores = new LinkedHashMap<>();
        String sql = "SELECT chave, valor FROM configuracao";

        try (PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                valores.put(rs.getString("chave"), rs.getString("valor"));
            }
        }
        return valores;
    }

    public String obter(String chave, String padrao) {
        String sql = "SELECT valor FROM configuracao WHERE chave = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, chave);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getString("valor") : padrao;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter configuracao", e);
        }
    }

    /** Grava (ou atualiza) uma chave. Devolve false quando a gravacao nao afetou linha alguma. */
    public boolean gravar(String chave, String valor) {
        String sql = "INSERT INTO configuracao (chave, valor) VALUES (?, ?) " +
                "ON CONFLICT (chave) DO UPDATE SET valor = EXCLUDED.valor";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, chave);
            stmt.setString(2, valor);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao gravar configuracao", e);
        }
    }
}

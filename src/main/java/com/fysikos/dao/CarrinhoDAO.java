package com.fysikos.dao;

import com.fysikos.model.Carrinho;
import com.fysikos.model.Cupom;
import com.fysikos.model.ItemCarrinho;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Acesso ao carrinho (tabelas carrinho e produto_carrinho).
 *
 * A linha da sacola e uma VARIANTE (o volume escolhido), nao o produto: e por
 * variante_id que tudo aqui e chaveado. O nome, o preco (ja com o promocional),
 * o volume e o estoque vem de produto/produto_variante na consulta.
 *
 * Os metodos que recebem uma Connection sao usados pelo CheckoutService, que
 * precisa de varias operacoes na mesma transacao; os demais abrem a propria
 * conexao.
 */
public class CarrinhoDAO {

    private static final String SELECT_ITENS =
            "SELECT pc.variante_id, pv.produto_id, p.nome, pv.volume, pc.quantidade, pc.selecionado, " +
            "COALESCE(pv.preco_promocional, pv.preco) AS preco, pv.quantidade_estoque " +
            "FROM produto_carrinho pc " +
            "JOIN produto_variante pv ON pv.id = pc.variante_id " +
            "JOIN produto p ON p.id = pv.produto_id ";

    public Carrinho obterOuCriar(int usuarioId) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            return obterOuCriar(conn, usuarioId);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter carrinho", e);
        }
    }

    public Carrinho obterOuCriar(Connection conn, int usuarioId) throws SQLException {
        int carrinhoId = obterOuCriarId(conn, usuarioId);
        Carrinho carrinho = new Carrinho(carrinhoId, usuarioId);
        carrinho.setItens(carregarItens(conn, carrinhoId));
        carrinho.setCupom(carregarCupom(conn, carrinhoId));
        return carrinho;
    }

    /**
     * Garante que o usuario tem um carrinho e devolve o id. O RETURNING evita
     * uma segunda consulta: o INSERT ja devolve a linha em conflito.
     */
    public int obterOuCriarId(Connection conn, int usuarioId) throws SQLException {
        String sql = "INSERT INTO carrinho (usuario_id) VALUES (?) " +
                "ON CONFLICT (usuario_id) DO UPDATE SET usuario_id = EXCLUDED.usuario_id " +
                "RETURNING id";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, usuarioId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }
        throw new SQLException("Nao foi possivel obter o carrinho do usuario " + usuarioId);
    }

    public List<ItemCarrinho> carregarItens(Connection conn, int carrinhoId) throws SQLException {
        List<ItemCarrinho> itens = new ArrayList<>();
        String sql = SELECT_ITENS + "WHERE pc.carrinho_id = ? ORDER BY p.nome";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, carrinhoId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    itens.add(new ItemCarrinho(
                            rs.getInt("variante_id"),
                            rs.getInt("produto_id"),
                            rs.getString("nome"),
                            rs.getString("volume"),
                            rs.getInt("quantidade"),
                            rs.getBigDecimal("preco"),
                            rs.getInt("quantidade_estoque"),
                            rs.getBoolean("selecionado")
                    ));
                }
            }
        }
        return itens;
    }

    /** Cupom escolhido na sacola, ou null se nao houver. */
    public Cupom carregarCupom(Connection conn, int carrinhoId) throws SQLException {
        String sql = "SELECT c.id, c.codigo, c.tipo_desconto, c.valor, c.validade, c.ativo " +
                "FROM carrinho ca JOIN cupom c ON c.id = ca.cupom_id WHERE ca.id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, carrinhoId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new Cupom(
                        rs.getInt("id"),
                        rs.getString("codigo"),
                        rs.getString("tipo_desconto"),
                        rs.getBigDecimal("valor"),
                        rs.getDate("validade").toLocalDate(),
                        rs.getBoolean("ativo")
                );
            }
        }
    }

    public void definirCupom(Connection conn, int carrinhoId, int cupomId) throws SQLException {
        String sql = "UPDATE carrinho SET cupom_id = ? WHERE id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, cupomId);
            stmt.setInt(2, carrinhoId);
            stmt.executeUpdate();
        }
    }

    public void limparCupom(Connection conn, int carrinhoId) throws SQLException {
        String sql = "UPDATE carrinho SET cupom_id = NULL WHERE id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, carrinhoId);
            stmt.executeUpdate();
        }
    }

    /**
     * Soma a quantidade se a variante ja estiver na sacola, senao insere. Passar
     * de novo pelo mesmo volume tambem remarca o item, como o front faz ao
     * adicionar pelo card do produto.
     */
    public void adicionarItem(int carrinhoId, int varianteId, int quantidade) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            adicionarItem(conn, carrinhoId, varianteId, quantidade);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao adicionar item ao carrinho", e);
        }
    }

    public void adicionarItem(Connection conn, int carrinhoId, int varianteId, int quantidade)
            throws SQLException {
        String sql = "INSERT INTO produto_carrinho (carrinho_id, variante_id, quantidade) VALUES (?, ?, ?) " +
                "ON CONFLICT (carrinho_id, variante_id) " +
                "DO UPDATE SET quantidade = produto_carrinho.quantidade + EXCLUDED.quantidade, " +
                "selecionado = TRUE";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, carrinhoId);
            stmt.setInt(2, varianteId);
            stmt.setInt(3, quantidade);
            stmt.executeUpdate();
        }
    }

    /** Troca a quantidade e/ou a marcacao. Campo null = nao mexe nele. */
    public boolean atualizarItem(int carrinhoId, int varianteId, Integer quantidade, Boolean selecionado) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            return atualizarItem(conn, carrinhoId, varianteId, quantidade, selecionado);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao atualizar item do carrinho", e);
        }
    }

    public boolean atualizarItem(Connection conn, int carrinhoId, int varianteId, Integer quantidade,
                                Boolean selecionado) throws SQLException {
        String sql = "UPDATE produto_carrinho SET quantidade = COALESCE(?, quantidade), " +
                "selecionado = COALESCE(?, selecionado) WHERE carrinho_id = ? AND variante_id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            if (quantidade == null) {
                stmt.setNull(1, java.sql.Types.INTEGER);
            } else {
                stmt.setInt(1, quantidade);
            }
            if (selecionado == null) {
                stmt.setNull(2, java.sql.Types.BOOLEAN);
            } else {
                stmt.setBoolean(2, selecionado);
            }
            stmt.setInt(3, carrinhoId);
            stmt.setInt(4, varianteId);
            return stmt.executeUpdate() > 0;
        }
    }

    public boolean removerItem(int carrinhoId, int varianteId) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            return removerItem(conn, carrinhoId, varianteId);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover item do carrinho", e);
        }
    }

    public boolean removerItem(Connection conn, int carrinhoId, int varianteId) throws SQLException {
        String sql = "DELETE FROM produto_carrinho WHERE carrinho_id = ? AND variante_id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, carrinhoId);
            stmt.setInt(2, varianteId);
            return stmt.executeUpdate() > 0;
        }
    }

    /** Usado pelo checkout: sai da sacola so o que foi comprado (os itens marcados). */
    public void removerSelecionados(Connection conn, int carrinhoId) throws SQLException {
        String sql = "DELETE FROM produto_carrinho WHERE carrinho_id = ? AND selecionado = TRUE";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, carrinhoId);
            stmt.executeUpdate();
        }
    }

    public void limpar(int carrinhoId) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            limpar(conn, carrinhoId);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao limpar o carrinho", e);
        }
    }

    public void limpar(Connection conn, int carrinhoId) throws SQLException {
        String sql = "DELETE FROM produto_carrinho WHERE carrinho_id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, carrinhoId);
            stmt.executeUpdate();
        }
    }
}

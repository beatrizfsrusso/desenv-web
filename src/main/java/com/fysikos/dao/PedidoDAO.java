package com.fysikos.dao;

import com.fysikos.model.Endereco;
import com.fysikos.model.ItemPedido;
import com.fysikos.model.Pagamento;
import com.fysikos.model.Pedido;
import com.fysikos.model.PedidoEvento;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Acesso a pedido e produto_pedido. Os metodos que recebem Connection sao
 * usados pelo CheckoutService dentro da transacao de checkout.
 *
 * O nome e o email do cliente vem do join com usuario e o codigo do cupom do
 * join com uso_cupom -> cupom: nada disso e coluna de pedido, e a tela "Meus
 * pedidos" do front precisa dos dois. A previsao de entrega tambem e calculada
 * na leitura (data do pedido mais o prazo da loja).
 */
public class PedidoDAO {

    private static final String SELECT_BASE =
            "SELECT pe.id, pe.usuario_id, pe.endereco_id, pe.data_hora, pe.status, pe.codigo_rastreio, " +
            "pe.valor_frete, pe.desconto, pe.valor_total, " +
            "u.nome AS cliente_nome, u.email AS cliente_email, c.codigo AS cupom_codigo " +
            "FROM pedido pe " +
            "LEFT JOIN usuario u ON u.id = pe.usuario_id " +
            "LEFT JOIN uso_cupom uc ON uc.pedido_id = pe.id " +
            "LEFT JOIN cupom c ON c.id = uc.id_cupom";

    private final ConfiguracaoDAO configuracaoDAO = new ConfiguracaoDAO();
    private final EnderecoDAO enderecoDAO = new EnderecoDAO();

    public Pedido inserir(Connection conn, Pedido pedido) throws SQLException {
        String sql = "INSERT INTO pedido (usuario_id, endereco_id, data_hora, status, valor_frete, " +
                "desconto, valor_total) VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setInt(1, pedido.getUsuarioId());
            stmt.setInt(2, pedido.getEnderecoId());
            stmt.setTimestamp(3, Timestamp.valueOf(pedido.getDataHora()));
            stmt.setString(4, pedido.getStatus());
            stmt.setBigDecimal(5, pedido.getValorFrete());
            stmt.setBigDecimal(6, pedido.getDesconto());
            stmt.setBigDecimal(7, pedido.getValorTotal());
            stmt.executeUpdate();

            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    pedido.setId(rs.getInt(1));
                }
            }
        }
        return pedido;
    }

    public void inserirItens(Connection conn, int pedidoId, List<ItemPedido> itens) throws SQLException {
        String sql = "INSERT INTO produto_pedido (pedido_id, variante_id, quantidade, preco_unitario, " +
                "volume, sku) VALUES (?, ?, ?, ?, ?, ?)";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (ItemPedido item : itens) {
                stmt.setInt(1, pedidoId);
                stmt.setInt(2, item.getVarianteId());
                stmt.setInt(3, item.getQuantidade());
                stmt.setBigDecimal(4, item.getPrecoUnitario());
                stmt.setString(5, item.getVolume());
                stmt.setString(6, item.getSku());
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }

    public List<Pedido> obterPorUsuario(int usuarioId) {
        String sql = SELECT_BASE + " WHERE pe.usuario_id = ? ORDER BY pe.data_hora DESC";
        int entregaDias = entregaDias();

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, usuarioId);
            try (ResultSet rs = stmt.executeQuery()) {
                List<Pedido> pedidos = new ArrayList<>();
                while (rs.next()) {
                    pedidos.add(completar(conn, mapear(rs, entregaDias)));
                }
                return pedidos;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter pedidos do usuario", e);
        }
    }

    public List<Pedido> obterTodos() {
        String sql = SELECT_BASE + " ORDER BY pe.data_hora DESC";
        int entregaDias = entregaDias();

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            List<Pedido> pedidos = new ArrayList<>();
            while (rs.next()) {
                pedidos.add(completar(conn, mapear(rs, entregaDias)));
            }
            return pedidos;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter pedidos", e);
        }
    }

    public Pedido obterPorId(int id) {
        String sql = SELECT_BASE + " WHERE pe.id = ?";
        int entregaDias = entregaDias();

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return completar(conn, mapear(rs, entregaDias));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter pedido", e);
        }
    }

    /**
     * Exclusao de verdade (e o que a tela do painel promete: o pedido sai do
     * sistema e dos relatorios). As tabelas que apontam para o pedido nao tem
     * ON DELETE CASCADE, entao a ordem aqui e apagar as dependentes primeiro.
     */
    public boolean remover(int id) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            conn.setAutoCommit(false);
            try {
                for (String tabela : List.of("uso_cupom", "pagamento", "produto_pedido", "pedido_evento")) {
                    try (PreparedStatement stmt = conn.prepareStatement(
                            "DELETE FROM " + tabela + " WHERE pedido_id = ?")) {
                        stmt.setInt(1, id);
                        stmt.executeUpdate();
                    }
                }

                boolean removeu;
                try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM pedido WHERE id = ?")) {
                    stmt.setInt(1, id);
                    removeu = stmt.executeUpdate() > 0;
                }

                conn.commit();
                return removeu;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover pedido", e);
        }
    }

    /** Prazo de entrega da loja, em dias (configuracao `entrega_dias`). */
    private int entregaDias() {
        try {
            return Integer.parseInt(configuracaoDAO.obter("entrega_dias", "0").trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private List<ItemPedido> carregarItens(Connection conn, int pedidoId) throws SQLException {
        List<ItemPedido> itens = new ArrayList<>();
        String sql = "SELECT pp.variante_id, pv.produto_id, p.nome, COALESCE(pp.volume, pv.volume) AS volume, " +
                "pp.quantidade, pp.preco_unitario " +
                "FROM produto_pedido pp " +
                "JOIN produto_variante pv ON pv.id = pp.variante_id " +
                "JOIN produto p ON p.id = pv.produto_id " +
                "WHERE pp.pedido_id = ? ORDER BY p.nome";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, pedidoId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    itens.add(new ItemPedido(
                            rs.getInt("variante_id"),
                            rs.getInt("produto_id"),
                            rs.getString("nome"),
                            rs.getString("volume"),
                            rs.getInt("quantidade"),
                            rs.getBigDecimal("preco_unitario")
                    ));
                }
            }
        }
        return itens;
    }

    private List<PedidoEvento> carregarEventos(Connection conn, int pedidoId) throws SQLException {
        List<PedidoEvento> eventos = new ArrayList<>();
        String sql = "SELECT id, pedido_id, etapa, titulo, local, data FROM pedido_evento " +
                "WHERE pedido_id = ? ORDER BY data";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, pedidoId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    eventos.add(new PedidoEvento(
                            rs.getInt("id"),
                            rs.getInt("pedido_id"),
                            rs.getString("etapa"),
                            rs.getString("titulo"),
                            rs.getString("local"),
                            rs.getTimestamp("data").toLocalDateTime()
                    ));
                }
            }
        }
        return eventos;
    }

    /** Itens, pagamento, endereco e timeline do pedido, na mesma conexao. */
    private Pedido completar(Connection conn, Pedido pedido) throws SQLException {
        pedido.setItens(carregarItens(conn, pedido.getId()));
        pedido.setPagamento(new PagamentoDAO().obterPorPedido(conn, pedido.getId()));
        pedido.setEventos(carregarEventos(conn, pedido.getId()));
        if (pedido.getEnderecoId() > 0) {
            Endereco endereco = enderecoDAO.obterPorId(conn, pedido.getEnderecoId());
            pedido.setEndereco(endereco);
        }
        return pedido;
    }

    private Pedido mapear(ResultSet rs, int entregaDias) throws SQLException {
        Pedido pedido = new Pedido(
                rs.getInt("id"),
                rs.getInt("usuario_id"),
                rs.getInt("endereco_id"),
                rs.getTimestamp("data_hora").toLocalDateTime(),
                rs.getString("status"),
                rs.getBigDecimal("valor_frete"),
                rs.getBigDecimal("desconto"),
                rs.getBigDecimal("valor_total")
        );
        pedido.setCodigoRastreio(rs.getString("codigo_rastreio"));
        pedido.setClienteNome(rs.getString("cliente_nome"));
        pedido.setClienteEmail(rs.getString("cliente_email"));
        pedido.setCupomCodigo(rs.getString("cupom_codigo"));
        pedido.setPrevisaoEntrega(rs.getTimestamp("data_hora").toLocalDateTime()
                .toLocalDate().plusDays(entregaDias));
        return pedido;
    }
}

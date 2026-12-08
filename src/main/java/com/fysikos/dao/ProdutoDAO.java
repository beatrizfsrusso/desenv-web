package com.fysikos.dao;

import com.fysikos.model.ImagemProduto;
import com.fysikos.model.Produto;
import com.fysikos.model.ProdutoVariante;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class ProdutoDAO {

    /**
     * A nota media e a contagem de avaliacoes vem da view produto_nota_media,
     * que o schema do banco define. O LEFT JOIN garante que produto sem
     * avaliacao nenhuma ainda apareca (com media null e contagem 0).
     */
    private static final String SELECT_BASE =
            "SELECT p.id, p.categoria_id, p.nome, p.descricao, p.preco, p.quantidade_estoque, p.ativo, " +
            "p.modo_uso, p.ingredientes, p.sustentabilidade, " +
            "v.media_nota, v.total_avaliacoes " +
            "FROM produto p LEFT JOIN produto_nota_media v ON v.produto_id = p.id";

    public List<Produto> obterTodos() {
        List<Produto> produtos = new ArrayList<>();
        String sql = SELECT_BASE;

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                produtos.add(completar(conn, mapear(rs)));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter produtos", e);
        }

        return produtos;
    }

    public List<Produto> obterPorCategoria(int categoriaId) {
        List<Produto> produtos = new ArrayList<>();
        String sql = SELECT_BASE + " WHERE p.categoria_id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, categoriaId);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    produtos.add(completar(conn, mapear(rs)));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter produtos por categoria", e);
        }

        return produtos;
    }

    public List<Produto> buscarPorNome(String termo) {
        List<Produto> produtos = new ArrayList<>();
        String sql = SELECT_BASE + " WHERE p.nome ILIKE ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, "%" + termo + "%");

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    produtos.add(completar(conn, mapear(rs)));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao buscar produtos por nome", e);
        }

        return produtos;
    }

    public Produto obterPorId(int id) {
        String sql = SELECT_BASE + " WHERE p.id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? completar(conn, mapear(rs)) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter produto", e);
        }
    }

    /** Variante usada dentro da transacao de checkout, que precisa da mesma conexao. */
    public Produto obterPorId(Connection conn, int id) throws SQLException {
        String sql = SELECT_BASE + " WHERE p.id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    /**
     * Cria o produto com o que o painel manda junto: variantes (uma por volume),
     * opcoes de filtro e imagens. Tudo na mesma transacao: um produto sem as
     * variantes nao apareceria na loja, entao nao pode ficar pela metade.
     */
    public Produto inserir(Produto produto, List<ProdutoVariante> variantes, List<String> caminhosImagens) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            conn.setAutoCommit(false);
            try {
                String sql = "INSERT INTO produto (categoria_id, nome, descricao, preco, quantidade_estoque, " +
                        "modo_uso, ingredientes, sustentabilidade, ativo) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

                try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    stmt.setInt(1, produto.getCategoriaId());
                    stmt.setString(2, produto.getNome());
                    stmt.setString(3, produto.getDescricao());
                    stmt.setBigDecimal(4, produto.getPreco());
                    stmt.setInt(5, produto.getQuantidadeEstoque());
                    stmt.setString(6, produto.getModoUso());
                    stmt.setString(7, produto.getIngredientes());
                    stmt.setString(8, produto.getSustentabilidade());
                    stmt.setBoolean(9, produto.isAtivo());
                    stmt.executeUpdate();

                    try (ResultSet rs = stmt.getGeneratedKeys()) {
                        if (rs.next()) {
                            produto.setId(rs.getInt(1));
                        }
                    }
                }

                if (variantes != null) {
                    for (ProdutoVariante variante : variantes) {
                        variante.setProdutoId(produto.getId());
                        inserirVariante(conn, variante);
                        produto.getVariantes().add(variante);
                    }
                }
                sincronizarOpcoes(conn, produto.getId(), produto.getOpcoes());
                sincronizarImagens(conn, produto.getId(), caminhosImagens);
                sincronizarEspelho(conn, produto.getId());

                conn.commit();
                return produto;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao inserir produto", e);
        }
    }

    /**
     * Atualiza os campos do produto. `caminhosImagens` null mantem as fotos como
     * estao (o painel sempre manda a lista completa; a rota antiga de imagens
     * mexe em uma foto por vez).
     */
    public boolean atualizar(Produto produto, List<String> caminhosImagens) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            conn.setAutoCommit(false);
            try {
                String sql = "UPDATE produto SET categoria_id = ?, nome = ?, descricao = ?, preco = ?, " +
                        "quantidade_estoque = ?, modo_uso = ?, ingredientes = ?, sustentabilidade = ?, " +
                        "ativo = ? WHERE id = ?";

                boolean atualizou;
                try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                    stmt.setInt(1, produto.getCategoriaId());
                    stmt.setString(2, produto.getNome());
                    stmt.setString(3, produto.getDescricao());
                    stmt.setBigDecimal(4, produto.getPreco());
                    stmt.setInt(5, produto.getQuantidadeEstoque());
                    stmt.setString(6, produto.getModoUso());
                    stmt.setString(7, produto.getIngredientes());
                    stmt.setString(8, produto.getSustentabilidade());
                    stmt.setBoolean(9, produto.isAtivo());
                    stmt.setInt(10, produto.getId());
                    atualizou = stmt.executeUpdate() > 0;
                }

                sincronizarOpcoes(conn, produto.getId(), produto.getOpcoes());
                sincronizarImagens(conn, produto.getId(), caminhosImagens);

                conn.commit();
                return atualizou;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao atualizar produto", e);
        }
    }

    /**
     * Exclusao logica: apagar um produto que ja foi vendido quebraria a foreign
     * key de produto_pedido. Marcar ativo = FALSE tira ele da loja e do painel
     * sem perder o historico (o front filtra por `ativo`).
     */
    public boolean remover(int id) {
        String sql = "UPDATE produto SET ativo = FALSE WHERE id = ?";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover produto", e);
        }
    }

    // ---------- Variantes ----------

    public ProdutoVariante obterVariante(int varianteId) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            return obterVariante(conn, varianteId);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao obter variante", e);
        }
    }

    public ProdutoVariante obterVariante(Connection conn, int varianteId) throws SQLException {
        String sql = "SELECT id, produto_id, volume, preco, preco_promocional, sku, quantidade_estoque " +
                "FROM produto_variante WHERE id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, varianteId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new ProdutoVariante(
                        rs.getInt("id"),
                        rs.getInt("produto_id"),
                        rs.getString("volume"),
                        rs.getBigDecimal("preco"),
                        rs.getBigDecimal("preco_promocional"),
                        rs.getString("sku"),
                        rs.getInt("quantidade_estoque")
                );
            }
        }
    }

    /** Tamanho da coluna sku no schema. */
    private static final int TAMANHO_SKU = 50;

    /**
     * Devolve um SKU livre: quando o codigo ja esta no banco, acrescenta um
     * numero no fim ("BOT-REN-090" vira "BOT-REN-090-2", depois "-3"...). Sem
     * isso, criar um produto com o codigo que o painel gerou e igual ao de outro
     * (inclusive de um produto ja excluido, que mantem as variantes para o
     * historico) estourava a constraint UNIQUE e virava 500.
     *
     * @param idIgnorado variante que mantem o proprio codigo (0 ao inserir).
     */
    private String skuLivre(Connection conn, String sku, int idIgnorado) throws SQLException {
        if (sku == null || sku.isBlank()) {
            return sku;
        }
        String base = sku.trim();
        if (base.length() > TAMANHO_SKU) {
            base = base.substring(0, TAMANHO_SKU);
        }
        String candidato = base;
        int numero = 2;
        while (skuEmUso(conn, candidato, idIgnorado)) {
            candidato = abreviar(base, "-" + numero);
            numero++;
        }
        return candidato;
    }

    private boolean skuEmUso(Connection conn, String sku, int idIgnorado) throws SQLException {
        String sql = "SELECT 1 FROM produto_variante WHERE sku = ? AND id <> ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, sku);
            stmt.setInt(2, idIgnorado);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Corta a base para o sufixo caber nos {@link #TAMANHO_SKU} caracteres da coluna. */
    private String abreviar(String base, String sufixo) {
        int limite = TAMANHO_SKU - sufixo.length();
        return (base.length() > limite ? base.substring(0, limite) : base) + sufixo;
    }

    public ProdutoVariante inserirVariante(ProdutoVariante variante) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            conn.setAutoCommit(false);
            try {
                inserirVariante(conn, variante);
                sincronizarEspelho(conn, variante.getProdutoId());
                conn.commit();
                return variante;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao inserir variante", e);
        }
    }

    private void inserirVariante(Connection conn, ProdutoVariante variante) throws SQLException {
        String sql = "INSERT INTO produto_variante (produto_id, volume, preco, preco_promocional, sku, " +
                "quantidade_estoque) VALUES (?, ?, ?, ?, ?, ?)";

        // O painel monta o SKU a partir do nome e do volume e nao tem como saber o
        // que ja existe no banco (o campo e so leitura). sku e UNIQUE, entao aqui o
        // codigo repetido ganha um numero no fim em vez de estourar a constraint.
        variante.setSku(skuLivre(conn, variante.getSku(), 0));

        try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setInt(1, variante.getProdutoId());
            stmt.setString(2, variante.getVolume());
            stmt.setBigDecimal(3, variante.getPreco());
            stmt.setBigDecimal(4, variante.getPrecoPromocional());
            stmt.setString(5, variante.getSku());
            stmt.setInt(6, variante.getQuantidadeEstoque());
            stmt.executeUpdate();

            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    variante.setId(rs.getInt(1));
                }
            }
        }
    }

    public boolean atualizarVariante(ProdutoVariante variante) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // SKU repetido ganha um numero no fim; o proprio id e ignorado para
                // um volume que mantem o codigo dele nao virar conflito consigo mesmo.
                variante.setSku(skuLivre(conn, variante.getSku(), variante.getId()));

                String sql = "UPDATE produto_variante SET volume = ?, preco = ?, preco_promocional = ?, " +
                        "sku = ?, quantidade_estoque = ? WHERE id = ?";

                boolean atualizou;
                try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                    stmt.setString(1, variante.getVolume());
                    stmt.setBigDecimal(2, variante.getPreco());
                    stmt.setBigDecimal(3, variante.getPrecoPromocional());
                    stmt.setString(4, variante.getSku());
                    stmt.setInt(5, variante.getQuantidadeEstoque());
                    stmt.setInt(6, variante.getId());
                    atualizou = stmt.executeUpdate() > 0;
                }

                sincronizarEspelho(conn, variante.getProdutoId());
                conn.commit();
                return atualizou;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao atualizar variante", e);
        }
    }

    /** Uma variante presa a um pedido ja feito nao pode sair da tabela. */
    public boolean varianteJaVendida(int varianteId) {
        String sql = "SELECT 1 FROM produto_pedido WHERE variante_id = ? LIMIT 1";

        try (Connection conn = ConnectionFactory.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, varianteId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao verificar variante em pedidos", e);
        }
    }

    public boolean removerVariante(int varianteId) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // O item da sacola some junto: a variante nao existe mais.
                try (PreparedStatement stmt = conn.prepareStatement(
                        "DELETE FROM produto_carrinho WHERE variante_id = ?")) {
                    stmt.setInt(1, varianteId);
                    stmt.executeUpdate();
                }

                int produtoId;
                try (PreparedStatement stmt = conn.prepareStatement(
                        "SELECT produto_id FROM produto_variante WHERE id = ?")) {
                    stmt.setInt(1, varianteId);
                    try (ResultSet rs = stmt.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return false;
                        }
                        produtoId = rs.getInt("produto_id");
                    }
                }

                boolean removeu;
                try (PreparedStatement stmt = conn.prepareStatement(
                        "DELETE FROM produto_variante WHERE id = ?")) {
                    stmt.setInt(1, varianteId);
                    removeu = stmt.executeUpdate() > 0;
                }

                sincronizarEspelho(conn, produtoId);
                conn.commit();
                return removeu;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover variante", e);
        }
    }

    /**
     * Da baixa no estoque da variante somente se houver saldo suficiente. A
     * condicao no WHERE faz a checagem e o decremento na mesma instrucao, entao
     * duas compras simultaneas nao conseguem levar o estoque a negativo.
     *
     * @return false se o estoque era insuficiente (nada foi alterado)
     */
    public boolean baixarEstoqueVariante(Connection conn, int varianteId, int quantidade) throws SQLException {
        String sql = "UPDATE produto_variante SET quantidade_estoque = quantidade_estoque - ? " +
                "WHERE id = ? AND quantidade_estoque >= ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, quantidade);
            stmt.setInt(2, varianteId);
            stmt.setInt(3, quantidade);
            return stmt.executeUpdate() > 0;
        }
    }

    /**
     * produto.preco/quantidade_estoque sao espelho da variante principal (a de
     * menor id): a coluna continua existindo desde o modelo antigo, de produto
     * unico, e algumas leituras antigas ainda olham para ela.
     */
    public void sincronizarEspelho(Connection conn, int produtoId) throws SQLException {
        String sql = "UPDATE produto SET " +
                "preco = COALESCE((SELECT v.preco FROM produto_variante v WHERE v.produto_id = produto.id " +
                "ORDER BY v.id LIMIT 1), produto.preco), " +
                "quantidade_estoque = COALESCE((SELECT v.quantidade_estoque FROM produto_variante v " +
                "WHERE v.produto_id = produto.id ORDER BY v.id LIMIT 1), produto.quantidade_estoque) " +
                "WHERE produto.id = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, produtoId);
            stmt.executeUpdate();
        }
    }

    /** Substitui o vinculo do produto com as opcoes de filtro pelo conjunto recebido. */
    private void sincronizarOpcoes(Connection conn, int produtoId, List<Integer> opcoes) throws SQLException {
        if (opcoes == null) {
            return;
        }
        try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM produto_opcao WHERE produto_id = ?")) {
            stmt.setInt(1, produtoId);
            stmt.executeUpdate();
        }
        if (opcoes.isEmpty()) {
            return;
        }
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO produto_opcao (produto_id, opcao_id) VALUES (?, ?)")) {
            for (Integer opcaoId : opcoes) {
                stmt.setInt(1, produtoId);
                stmt.setInt(2, opcaoId);
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }

    /** Substitui as fotos do produto. A primeira da lista fica como principal. */
    private void sincronizarImagens(Connection conn, int produtoId, List<String> caminhos) throws SQLException {
        if (caminhos == null) {
            return;
        }
        try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM imagem_produto WHERE produto_id = ?")) {
            stmt.setInt(1, produtoId);
            stmt.executeUpdate();
        }
        if (caminhos.isEmpty()) {
            return;
        }
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO imagem_produto (produto_id, caminho, principal) VALUES (?, ?, ?)")) {
            boolean principal = true;
            for (String caminho : caminhos) {
                stmt.setInt(1, produtoId);
                stmt.setString(2, caminho);
                stmt.setBoolean(3, principal);
                stmt.addBatch();
                principal = false;
            }
            stmt.executeBatch();
        }
    }

    private Produto mapear(ResultSet rs) throws SQLException {
        Produto produto = new Produto(
                rs.getInt("id"),
                rs.getInt("categoria_id"),
                rs.getString("nome"),
                rs.getString("descricao"),
                rs.getBigDecimal("preco"),
                rs.getInt("quantidade_estoque"),
                rs.getBoolean("ativo"),
                // getBigDecimal devolve null quando a view nao tem linha para o produto
                rs.getBigDecimal("media_nota"),
                rs.getInt("total_avaliacoes")
        );
        produto.setModoUso(rs.getString("modo_uso"));
        produto.setIngredientes(rs.getString("ingredientes"));
        produto.setSustentabilidade(rs.getString("sustentabilidade"));
        return produto;
    }

    /** Sobe opcoes, variantes e imagens do produto, mantendo a leitura na mesma conexao. */
    private Produto completar(Connection conn, Produto produto) throws SQLException {
        produto.setOpcoes(carregarOpcoes(conn, produto.getId()));
        produto.setVariantes(carregarVariantes(conn, produto.getId()));
        produto.setImagens(carregarImagens(conn, produto.getId()));
        return produto;
    }

    private List<Integer> carregarOpcoes(Connection conn, int produtoId) throws SQLException {
        List<Integer> opcoes = new ArrayList<>();
        String sql = "SELECT opcao_id FROM produto_opcao WHERE produto_id = ? ORDER BY opcao_id";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, produtoId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    opcoes.add(rs.getInt("opcao_id"));
                }
            }
        }
        return opcoes;
    }

    private List<ProdutoVariante> carregarVariantes(Connection conn, int produtoId) throws SQLException {
        List<ProdutoVariante> variantes = new ArrayList<>();
        String sql = "SELECT id, produto_id, volume, preco, preco_promocional, sku, quantidade_estoque " +
                "FROM produto_variante WHERE produto_id = ? ORDER BY id";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, produtoId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    variantes.add(new ProdutoVariante(
                            rs.getInt("id"),
                            rs.getInt("produto_id"),
                            rs.getString("volume"),
                            rs.getBigDecimal("preco"),
                            rs.getBigDecimal("preco_promocional"),
                            rs.getString("sku"),
                            rs.getInt("quantidade_estoque")
                    ));
                }
            }
        }
        return variantes;
    }

    private List<ImagemProduto> carregarImagens(Connection conn, int produtoId) throws SQLException {
        List<ImagemProduto> imagens = new ArrayList<>();
        String sql = "SELECT id, produto_id, caminho, principal FROM imagem_produto WHERE produto_id = ? ORDER BY id";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, produtoId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    imagens.add(new ImagemProduto(
                            rs.getInt("id"),
                            rs.getInt("produto_id"),
                            rs.getString("caminho"),
                            rs.getBoolean("principal")
                    ));
                }
            }
        }
        return imagens;
    }
}

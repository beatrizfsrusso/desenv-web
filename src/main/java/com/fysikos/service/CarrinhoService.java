package com.fysikos.service;

import com.fysikos.dao.CarrinhoDAO;
import com.fysikos.dao.ConnectionFactory;
import com.fysikos.dao.CupomDAO;
import com.fysikos.model.Carrinho;
import com.fysikos.model.Cupom;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;

/**
 * Monta a resposta completa da sacola: itens (com nome, preco, volume e estoque
 * da variante), o cupom marcado e os valores (subtotal, desconto, frete, total).
 *
 * O carrinho cru, vindo do DAO, so tem as linhas; os valores sao calculados
 * aqui com as mesmas {@link RegrasDeCompra} que o checkout usa depois. A
 * validacao de cupom tambem mora aqui, para valer o mesmo quando o cupom e
 * anexado na sacola (PUT /api/carrinho/cupom) e quando o pedido e fechado.
 */
public class CarrinhoService {

    private final CarrinhoDAO carrinhoDAO = new CarrinhoDAO();
    private final CupomDAO cupomDAO = new CupomDAO();

    /** Cupom recusado: vira 400 na resposta, com a mensagem daqui. */
    public static class CupomInvalidoException extends Exception {
        public CupomInvalidoException(String mensagem) {
            super(mensagem);
        }
    }

    public Carrinho carregar(int usuarioId) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            return carregar(conn, usuarioId);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao carregar o carrinho", e);
        }
    }

    public Carrinho carregar(Connection conn, int usuarioId) throws SQLException {
        Carrinho carrinho = carrinhoDAO.obterOuCriar(conn, usuarioId);
        calcularValores(carrinho);
        return carrinho;
    }

    /** Anexa um cupom a sacola, depois de validar. Devolve a sacola ja com os novos valores. */
    public Carrinho aplicarCupom(int usuarioId, String codigo) throws CupomInvalidoException {
        try (Connection conn = ConnectionFactory.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Carrinho carrinho = carrinhoDAO.obterOuCriar(conn, usuarioId);
                Cupom cupom = validarCupom(conn, cupomDAO, codigo, usuarioId);
                carrinhoDAO.definirCupom(conn, carrinho.getId(), cupom.getId());
                conn.commit();

                carrinho.setCupom(cupom);
                calcularValores(carrinho);
                return carrinho;
            } catch (SQLException | CupomInvalidoException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao aplicar o cupom", e);
        }
    }

    /** Tira o cupom da sacola. Nao ha o que validar: o desconto simplesmente some. */
    public Carrinho removerCupom(int usuarioId) {
        try (Connection conn = ConnectionFactory.getConnection()) {
            Carrinho carrinho = carrinhoDAO.obterOuCriar(conn, usuarioId);
            carrinhoDAO.limparCupom(conn, carrinho.getId());
            carrinho.setCupom(null);
            calcularValores(carrinho);
            return carrinho;
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao remover o cupom", e);
        }
    }

    /**
     * Regras do cupom: precisa existir e estar ativo, nao pode estar vencido e
     * cada usuario so usa o mesmo cupom uma vez. Codigo vazio devolve null
     * (comprar sem cupom e valido).
     */
    public static Cupom validarCupom(Connection conn, CupomDAO cupomDAO, String codigo, int usuarioId)
            throws SQLException, CupomInvalidoException {

        if (codigo == null || codigo.isBlank()) {
            return null;
        }

        Cupom cupom = cupomDAO.obterPorCodigo(conn, codigo.trim());
        if (cupom == null || !cupom.isAtivo()) {
            throw new CupomInvalidoException("Cupom inexistente ou inativo");
        }
        if (cupom.getValidade().isBefore(LocalDate.now())) {
            throw new CupomInvalidoException("Cupom vencido em " + cupom.getValidade());
        }
        if (cupomDAO.jaUsado(conn, cupom.getId(), usuarioId)) {
            throw new CupomInvalidoException("Voce ja usou este cupom");
        }
        return cupom;
    }

    /** Preenche desconto, frete e total a partir dos itens marcados e do cupom da sacola. */
    public static void calcularValores(Carrinho carrinho) {
        BigDecimal subtotal = carrinho.getSubtotal();
        carrinho.setDesconto(RegrasDeCompra.descontoPara(carrinho.getCupom(), subtotal));
        carrinho.setFrete(RegrasDeCompra.fretePara(subtotal));
    }
}

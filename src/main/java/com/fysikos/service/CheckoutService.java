package com.fysikos.service;

import com.fysikos.dao.CarrinhoDAO;
import com.fysikos.dao.ConnectionFactory;
import com.fysikos.dao.ConfiguracaoDAO;
import com.fysikos.dao.CupomDAO;
import com.fysikos.dao.EnderecoDAO;
import com.fysikos.dao.PagamentoDAO;
import com.fysikos.dao.PedidoDAO;
import com.fysikos.dao.ProdutoDAO;
import com.fysikos.model.Carrinho;
import com.fysikos.model.Cupom;
import com.fysikos.model.Endereco;
import com.fysikos.model.ItemCarrinho;
import com.fysikos.model.ItemPedido;
import com.fysikos.model.Pagamento;
import com.fysikos.model.Pedido;
import com.fysikos.model.ProdutoVariante;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Fecha o carrinho: cria o pedido, baixa o estoque, registra o pagamento e
 * consome o cupom, tudo na mesma transacao.
 *
 * S0 os itens MARCADOS na sacola entram na compra; o cupom e o que ja estava
 * anexado ao carrinho (PUT /api/carrinho/cupom), com a mesma validacao de
 * quantidade/validade/uso unico de antes.
 *
 * O pagamento e SIMULADO. Nao existe gateway, adquirente nem dado de cartao:
 * no cartao o registro nasce APROVADO e no PIX nasce PENDENTE com um codigo
 * copia-e-cola, que a tela confirma em seguida (POST /api/pedidos/{id}/pagamento).
 * Trocar isso por uma integracao real significaria substituir apenas o trecho
 * marcado em {@link #finalizar}.
 */
public class CheckoutService {

    /**
     * Status do pedido ao sair do checkout. O schema do banco usa PAGO, ENVIADO,
     * ENTREGUE, AGUARDANDO_PAGAMENTO e CANCELADO. No cartao o pagamento ja nasce
     * aprovado (pedido PAGO); no PIX o pedido fica aguardando ate a confirmacao.
     */
    public static final String STATUS_PEDIDO_PAGO = "PAGO";
    public static final String STATUS_PEDIDO_AGUARDANDO_PAGAMENTO = "AGUARDANDO_PAGAMENTO";
    public static final String STATUS_PAGAMENTO_APROVADO = "APROVADO";
    public static final String STATUS_PAGAMENTO_PENDENTE = "PENDENTE";

    public static final String METODO_PIX = "PIX";
    public static final String METODO_CARTAO = "CARTAO_CREDITO";

    private static final String METODO_PAGAMENTO_PADRAO = METODO_PIX;
    /** Prazo do PIX quando a loja nao tem `pix_validade_minutos` configurado. */
    private static final int PIX_VALIDADE_MINUTOS_PADRAO = 30;

    private final CarrinhoDAO carrinhoDAO = new CarrinhoDAO();
    private final PedidoDAO pedidoDAO = new PedidoDAO();
    private final PagamentoDAO pagamentoDAO = new PagamentoDAO();
    private final ProdutoDAO produtoDAO = new ProdutoDAO();
    private final CupomDAO cupomDAO = new CupomDAO();
    private final EnderecoDAO enderecoDAO = new EnderecoDAO();
    private final ConfiguracaoDAO configuracaoDAO = new ConfiguracaoDAO();

    /** Erro de regra de negocio: vira 400 na resposta, nao 500. */
    public static class CheckoutException extends Exception {
        public CheckoutException(String mensagem) {
            super(mensagem);
        }
    }

    public Pedido finalizar(int usuarioId, int enderecoId, String cupomCodigo, String metodoPagamento)
            throws CheckoutException {
        return finalizar(usuarioId, enderecoId, cupomCodigo, metodoPagamento, null, null);
    }

    /**
     * @param totalEsperado valor que o cliente viu na tela; se nao bater com o
     *                      total calculado aqui, o pedido e recusado em vez de
     *                      cobrar outro valor (preco ou frete mudaram no meio).
     * @param parcelas      numero de parcelas do cartao; PIX e sempre a vista.
     */
    public Pedido finalizar(int usuarioId, int enderecoId, String cupomCodigo, String metodoPagamento,
                            BigDecimal totalEsperado, Integer parcelas) throws CheckoutException {

        Connection conn = null;
        try {
            conn = ConnectionFactory.getConnection();
            conn.setAutoCommit(false);

            Carrinho carrinho = carrinhoDAO.obterOuCriar(conn, usuarioId);
            if (carrinho.getItensSelecionados().isEmpty()) {
                throw new CheckoutException("Nenhum item marcado na sacola para finalizar");
            }

            Endereco endereco = enderecoDAO.obterPorId(conn, enderecoId);
            if (endereco == null || endereco.getUsuarioId() != usuarioId) {
                throw new CheckoutException("Endereco de entrega invalido");
            }

            String metodo = normalizarMetodo(metodoPagamento);
            boolean pix = METODO_PIX.equals(metodo);

            // O codigo do cupom vem da sacola; o do corpo so vale se ela nao tiver nenhum.
            String codigoDoCupom = carrinho.getCupom() != null ? carrinho.getCupom().getCodigo() : cupomCodigo;

            BigDecimal subtotal = carrinho.getSubtotal();
            BigDecimal frete = RegrasDeCompra.fretePara(subtotal);

            // As mesmas regras que valeram quando o cupom foi anexado a sacola.
            Cupom cupom = null;
            try {
                cupom = CarrinhoService.validarCupom(conn, cupomDAO, codigoDoCupom, usuarioId);
            } catch (CarrinhoService.CupomInvalidoException e) {
                throw new CheckoutException(e.getMessage());
            }
            BigDecimal desconto = RegrasDeCompra.descontoPara(cupom, subtotal);
            BigDecimal total = RegrasDeCompra.totalPara(subtotal, frete, desconto);

            if (totalEsperado != null && totalEsperado.subtract(total).abs().compareTo(new BigDecimal("0.01")) > 0) {
                throw new CheckoutException("O valor da compra mudou (agora " + total
                        + "). Volte para a sacola e confira antes de finalizar.");
            }

            // Reserva o estoque antes de criar o pedido: se algum item faltar,
            // a excecao derruba a transacao inteira e nada fica pela metade.
            List<ItemPedido> itens = new ArrayList<>();
            for (ItemCarrinho item : carrinho.getItensSelecionados()) {
                ProdutoVariante variante = produtoDAO.obterVariante(conn, item.getVarianteId());
                if (variante == null) {
                    throw new CheckoutException("Volume indisponivel: " + item.getNome());
                }
                if (!produtoDAO.baixarEstoqueVariante(conn, item.getVarianteId(), item.getQuantidade())) {
                    throw new CheckoutException(
                            "Estoque insuficiente para: " + item.getNome() + " " + item.getVolume()
                                    + " (disponivel: " + variante.getQuantidadeEstoque() + ")");
                }
                ItemPedido itemPedido = new ItemPedido(
                        item.getVarianteId(),
                        variante.getProdutoId(),
                        item.getNome(),
                        variante.getVolume(),
                        item.getQuantidade(),
                        item.getPrecoUnitario());
                itemPedido.setSku(variante.getSku());
                itens.add(itemPedido);
                produtoDAO.sincronizarEspelho(conn, variante.getProdutoId());
            }

            Pedido pedido = new Pedido();
            pedido.setUsuarioId(usuarioId);
            pedido.setEnderecoId(enderecoId);
            pedido.setDataHora(LocalDateTime.now());
            pedido.setStatus(pix ? STATUS_PEDIDO_AGUARDANDO_PAGAMENTO : STATUS_PEDIDO_PAGO);
            pedido.setValorFrete(frete);
            pedido.setDesconto(desconto);
            pedido.setValorTotal(total);
            pedidoDAO.inserir(conn, pedido);
            pedidoDAO.inserirItens(conn, pedido.getId(), itens);

            // ---- Pagamento simulado: nenhuma cobranca acontece de verdade ----
            LocalDateTime agora = LocalDateTime.now();
            Pagamento pagamento = new Pagamento();
            pagamento.setPedidoId(pedido.getId());
            pagamento.setMetodo(metodo);
            pagamento.setValor(total);
            pagamento.setParcelas(pix ? 1 : parcelasValidadas(parcelas));
            if (pix) {
                pagamento.setStatus(STATUS_PAGAMENTO_PENDENTE);
                pagamento.setPixCodigo(gerarCodigoPix(pedido.getId(), total));
                pagamento.setExpiraEm(agora.plusMinutes(pixValidadeMinutos()));
            } else {
                pagamento.setStatus(STATUS_PAGAMENTO_APROVADO);
            }
            pagamento.setDataPagamento(agora);
            pagamentoDAO.inserir(conn, pagamento);

            if (cupom != null) {
                cupomDAO.registrarUso(conn, cupom.getId(), usuarioId, pedido.getId());
            }

            // Sai da sacola so o que foi comprado; o que ficou desmarcado continua la.
            carrinhoDAO.removerSelecionados(conn, carrinho.getId());
            carrinhoDAO.limparCupom(conn, carrinho.getId());

            conn.commit();

            // Reler o pedido ja gravado devolve a mesma coisa que GET /api/pedidos/{id}:
            // nome do cliente, cupom usado e a previsao de entrega (prazo da loja).
            Pedido salvo = pedidoDAO.obterPorId(pedido.getId());
            return salvo != null ? salvo : pedido;

        } catch (CheckoutException e) {
            desfazer(conn);
            throw e;
        } catch (SQLException e) {
            desfazer(conn);
            throw new RuntimeException("Erro ao finalizar o pedido", e);
        } finally {
            fechar(conn);
        }
    }

    /**
     * Renova o codigo PIX de um pedido que ainda espera pagamento
     * (POST /api/pedidos/{id}/pix). Nao ha gateway: e o mesmo PIX simulado,
     * com codigo e vencimento novos. O pedido inteiro volta na resposta, como
     * nas outras rotas de pedido.
     */
    public Pedido renovarPix(Pedido pedido) throws CheckoutException {
        Pagamento pagamento = pagamentoDAO.obterPorPedido(pedido.getId());
        if (pagamento == null) {
            throw new CheckoutException("Este pedido nao tem pagamento registrado");
        }
        if (!METODO_PIX.equalsIgnoreCase(pagamento.getMetodo())) {
            throw new CheckoutException("Este pedido nao foi pago por PIX");
        }
        if (!STATUS_PAGAMENTO_PENDENTE.equalsIgnoreCase(pagamento.getStatus())) {
            throw new CheckoutException("Este PIX ja foi confirmado");
        }

        LocalDateTime agora = LocalDateTime.now();
        pagamento.setPixCodigo(gerarCodigoPix(pedido.getId(), pagamento.getValor()));
        pagamento.setExpiraEm(agora.plusMinutes(pixValidadeMinutos()));

        try (Connection conn = ConnectionFactory.getConnection()) {
            pagamentoDAO.atualizar(conn, pagamento);
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao renovar o PIX", e);
        }

        return pedidoDAO.obterPorId(pedido.getId());
    }

    /**
     * Simula o aviso do banco de que o PIX caiu (POST /api/pedidos/{id}/pagamento):
     * marca o pagamento como APROVADO e o pedido como PAGO.
     */
    public Pedido confirmarPagamento(Pedido pedido) throws CheckoutException {
        Pagamento pagamento = pagamentoDAO.obterPorPedido(pedido.getId());
        if (pagamento == null) {
            throw new CheckoutException("Este pedido nao tem pagamento registrado");
        }
        if (STATUS_PAGAMENTO_APROVADO.equalsIgnoreCase(pagamento.getStatus())) {
            throw new CheckoutException("Este pagamento ja foi confirmado");
        }

        LocalDateTime agora = LocalDateTime.now();
        pagamento.setStatus(STATUS_PAGAMENTO_APROVADO);
        pagamento.setDataPagamento(agora);

        try (Connection conn = ConnectionFactory.getConnection()) {
            conn.setAutoCommit(false);
            try {
                pagamentoDAO.atualizar(conn, pagamento);
                try (var stmt = conn.prepareStatement("UPDATE pedido SET status = ? WHERE id = ?")) {
                    stmt.setString(1, STATUS_PEDIDO_PAGO);
                    stmt.setInt(2, pedido.getId());
                    stmt.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erro ao confirmar o pagamento", e);
        }

        return pedidoDAO.obterPorId(pedido.getId());
    }

    private int pixValidadeMinutos() {
        try {
            return Integer.parseInt(
                    configuracaoDAO.obter("pix_validade_minutos", String.valueOf(PIX_VALIDADE_MINUTOS_PADRAO)).trim());
        } catch (NumberFormatException e) {
            return PIX_VALIDADE_MINUTOS_PADRAO;
        }
    }

    /**
     * "Codigo" PIX simulado no formato copia-e-cola (a chave aleatoria no
     * lugar da chave real do lojista). Nao e um PIX pagavel de verdade.
     */
    private String gerarCodigoPix(int pedidoId, BigDecimal valor) {
        return "00020126580014BR.GOV.BCB.PIX0136"
                + UUID.randomUUID()
                + "5204000053039865802BR5913FYSIKOS LTDA6013FORTALEZA"
                + "62110507PED" + padEsquerda(pedidoId, 4)
                + "5404" + valor.toPlainString();
    }

    private String padEsquerda(int valor, int tamanho) {
        StringBuilder texto = new StringBuilder(String.valueOf(valor));
        while (texto.length() < tamanho) {
            texto.insert(0, '0');
        }
        return texto.toString();
    }

    private int parcelasValidadas(Integer parcelas) {
        if (parcelas == null || parcelas < 1) {
            return 1;
        }
        int maximo = parcelasMaximas();
        return Math.min(parcelas, maximo);
    }

    private int parcelasMaximas() {
        try {
            return Math.max(1, Integer.parseInt(configuracaoDAO.obter("parcelas_maximas", "1").trim()));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private String normalizarMetodo(String metodo) {
        if (metodo == null || metodo.isBlank()) {
            return METODO_PAGAMENTO_PADRAO;
        }
        String limpo = metodo.trim().toUpperCase(Locale.ROOT);
        return limpo.length() > 30 ? limpo.substring(0, 30) : limpo;
    }

    private void desfazer(Connection conn) {
        if (conn == null) {
            return;
        }
        try {
            conn.rollback();
        } catch (SQLException ignored) {
            // Se o rollback falhou, a conexao sera descartada de qualquer forma.
        }
    }

    private void fechar(Connection conn) {
        if (conn == null) {
            return;
        }
        try {
            conn.close();
        } catch (SQLException ignored) {
            // Nada util a fazer aqui.
        }
    }
}

package com.fysikos.controller;

import com.fysikos.dao.PedidoDAO;
import com.fysikos.model.Pedido;
import com.fysikos.service.CheckoutService;
import com.fysikos.util.CorpoInvalidoException;
import com.fysikos.util.CorpoJson;
import com.fysikos.util.Sessao;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Pedidos e checkout.
 *
 *   GET    /api/pedidos                 pedidos do usuario logado
 *   GET    /api/pedidos?usuarioId=N     so administrador (ou o proprio usuario)
 *   GET    /api/pedidos?todos=true      so administrador: todos os pedidos (relatorio de vendas)
 *   GET    /api/pedidos/{id}            detalhe com itens, endereco e pagamento
 *   POST   /api/pedidos/checkout        fecha o carrinho
 *   POST   /api/pedidos/{id}/pix        renovar o codigo PIX (vencido)
 *   POST   /api/pedidos/{id}/pagamento  simula a confirmacao do pagamento
 *   DELETE /api/pedidos/{id}            exclusao de verdade (dono ou administrador)
 *
 * As rotas com id sao do dono do pedido ou de um administrador; quando nao e
 * de ninguem responde 404 em vez de 403, para nao revelar que o pedido existe.
 */
@WebServlet("/api/pedidos/*")
public class PedidoServlet extends HttpServlet {

    private final PedidoDAO pedidoDAO = new PedidoDAO();
    private final CheckoutService checkoutService = new CheckoutService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();

        if (path == null || path.equals("/")) {
            listar(req, resp);
            return;
        }

        Pedido pedido = pedidoDoDono(req, resp);
        if (pedido == null) {
            return;
        }
        Resposta.ok(resp, pedido);
    }

    private void listar(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String usuarioIdParam = req.getParameter("usuarioId");
        boolean administrador = Sessao.administrador(req);

        if (usuarioIdParam != null && !usuarioIdParam.isBlank()) {
            int alvo;
            try {
                alvo = Integer.parseInt(usuarioIdParam);
            } catch (NumberFormatException e) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "usuarioId deve ser um numero inteiro");
                return;
            }
            if (!administrador && alvo != Sessao.usuarioId(req)) {
                Resposta.erro(resp, HttpServletResponse.SC_FORBIDDEN, "Voce so pode ver seus proprios pedidos");
                return;
            }
            Resposta.ok(resp, pedidoDAO.obterPorUsuario(alvo));
            return;
        }

        if (administrador && "true".equalsIgnoreCase(req.getParameter("todos"))) {
            Resposta.ok(resp, pedidoDAO.obterTodos());
            return;
        }

        List<Pedido> pedidos = pedidoDAO.obterPorUsuario(Sessao.usuarioId(req));
        Resposta.ok(resp, pedidos);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();

        if (path == null || path.equals("/checkout")) {
            finalizar(req, resp);
            return;
        }

        // /{id}/pix e /{id}/pagamento mexem no pedido: precisa ser o dono (ou admin).
        boolean renovarPix = path.endsWith("/pix");
        boolean confirmarPagamento = path.endsWith("/pagamento");
        if (!renovarPix && !confirmarPagamento) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Use POST /api/pedidos/checkout para fechar o pedido");
            return;
        }

        Pedido pedido = pedidoDoDono(req, resp);
        if (pedido == null) {
            return;
        }

        try {
            Resposta.ok(resp, renovarPix
                    ? checkoutService.renovarPix(pedido)
                    : checkoutService.confirmarPagamento(pedido));
        } catch (CheckoutService.CheckoutException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    /**
     * Exclusao de verdade: e o que a tela do painel promete quando avisa que o
     * pedido sai do sistema e dos relatorios.
     */
    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Pedido pedido = pedidoDoDono(req, resp);
        if (pedido == null) {
            return;
        }

        if (pedidoDAO.remover(pedido.getId())) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            Resposta.erroNaoEncontrado(resp, "Pedido nao encontrado");
        }
    }

    private void finalizar(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            CorpoJson corpo = CorpoJson.ler(req);

            int enderecoId = corpo.inteiroObrigatorio("enderecoId");
            String metodoPagamento = corpo.texto("metodoPagamento");
            Integer parcelas = corpo.inteiro("parcelas");
            // O valor que a pessoa viu na tela, para recusar a compra em vez de
            // cobrar outro valor se o preco ou o frete tiverem mudado no meio.
            // Vazio quando o checkout nao confere (POST /pedidos/checkout direto).
            String valorEsperado = corpo.texto("totalEsperado");
            BigDecimal totalEsperado = valorEsperado == null || valorEsperado.isBlank()
                    ? null
                    : new BigDecimal(valorEsperado);

            Pedido pedido = checkoutService.finalizar(
                    Sessao.usuarioId(req), enderecoId, corpo.texto("cupomCodigo"), metodoPagamento,
                    totalEsperado, parcelas);

            Resposta.criado(resp, pedido);

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (NumberFormatException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "totalEsperado deve ser um numero decimal");
        } catch (CheckoutService.CheckoutException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    /**
     * Pedido que o usuario da sessao pode ver (o proprio ou, para
     * administrador, qualquer um). Ja responde o erro quando nao ha pedido para
     * devolver, e o null diz ao chamador para parar.
     */
    private Pedido pedidoDoDono(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer id = idDaRota(req.getPathInfo());
        if (id == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Identificador invalido na URL");
            return null;
        }

        Pedido pedido = pedidoDAO.obterPorId(id);
        if (pedido == null || !podeVer(req, pedido)) {
            Resposta.erroNaoEncontrado(resp, "Pedido nao encontrado");
            return null;
        }
        return pedido;
    }

    private boolean podeVer(HttpServletRequest req, Pedido pedido) {
        return Sessao.administrador(req) || Integer.valueOf(pedido.getUsuarioId()).equals(Sessao.usuarioId(req));
    }

    /** Extrai o id de "/{id}", "/{id}/pix" ou "/{id}/pagamento". */
    private Integer idDaRota(String path) {
        if (path == null || path.length() < 2) {
            return null;
        }
        String[] partes = path.substring(1).split("/");
        try {
            return Integer.parseInt(partes[0]);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

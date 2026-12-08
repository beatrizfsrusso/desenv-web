package com.fysikos.controller;

import com.fysikos.dao.CarrinhoDAO;
import com.fysikos.dao.ProdutoDAO;
import com.fysikos.model.Carrinho;
import com.fysikos.model.ItemCarrinho;
import com.fysikos.model.ProdutoVariante;
import com.fysikos.service.CarrinhoService;
import com.fysikos.util.CorpoInvalidoException;
import com.fysikos.util.CorpoJson;
import com.fysikos.util.Sessao;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Carrinho do usuario logado. Nao ha id na rota: o carrinho e sempre o da
 * sessao, entao um usuario nao consegue mexer no carrinho de outro.
 *
 * A linha da sacola e uma VARIANTE (o volume escolhido) e toda resposta traz a
 * sacola inteira ja com os valores (subtotal, desconto, frete, total), porque e
 * isso que o front usa para redesenhar a tela a cada mudanca.
 *
 * Rotas:
 *   GET    /api/carrinho                        sacola com itens, cupom e valores
 *   POST   /api/carrinho/itens                  adiciona {varianteId, quantidade}
 *   PUT    /api/carrinho/itens/{varianteId}     define {quantidade} e/ou {selecionado}
 *   DELETE /api/carrinho/itens/{varianteId}     remove o item
 *   PUT    /api/carrinho/cupom                  anexa {codigo} a sacola
 *   DELETE /api/carrinho/cupom                  tira o cupom da sacola
 *   DELETE /api/carrinho                        esvazia a sacola
 */
@WebServlet("/api/carrinho/*")
public class CarrinhoServlet extends HttpServlet {

    private static final String PREFIXO_ITENS = "/itens/";

    private final CarrinhoDAO carrinhoDAO = new CarrinhoDAO();
    private final ProdutoDAO produtoDAO = new ProdutoDAO();
    private final CarrinhoService carrinhoService = new CarrinhoService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Resposta.ok(resp, carrinhoService.carregar(Sessao.usuarioId(req)));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();
        if (path == null || !path.equals("/itens")) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Use POST /api/carrinho/itens para adicionar um item a sacola");
            return;
        }

        int usuarioId = Sessao.usuarioId(req);

        try {
            CorpoJson corpo = CorpoJson.ler(req);
            int varianteId = corpo.inteiroObrigatorio("varianteId");
            int quantidade = corpo.inteiroObrigatorio("quantidade");

            if (quantidade <= 0) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "A quantidade deve ser maior que zero");
                return;
            }

            ProdutoVariante variante = produtoDAO.obterVariante(varianteId);
            if (variante == null) {
                Resposta.erroNaoEncontrado(resp, "Volume nao encontrado");
                return;
            }

            Carrinho carrinho = carrinhoDAO.obterOuCriar(usuarioId);

            // O estoque e checado sobre o total que ficaria na sacola, nao
            // apenas sobre a quantidade recebida agora.
            int jaNaSacola = carrinho.getItens().stream()
                    .filter(item -> item.getVarianteId() == varianteId)
                    .mapToInt(ItemCarrinho::getQuantidade)
                    .findFirst()
                    .orElse(0);

            if (jaNaSacola + quantidade > variante.getQuantidadeEstoque()) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Estoque insuficiente: disponivel " + variante.getQuantidadeEstoque()
                                + ", solicitado " + (jaNaSacola + quantidade));
                return;
            }

            carrinhoDAO.adicionarItem(carrinho.getId(), varianteId, quantidade);
            Resposta.ok(resp, carrinhoService.carregar(usuarioId));

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();
        int usuarioId = Sessao.usuarioId(req);

        if (path != null && path.equals("/cupom")) {
            aplicarCupom(req, resp, usuarioId);
            return;
        }

        Integer varianteId = varianteIdDaRota(path);
        if (varianteId == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Use PUT /api/carrinho/itens/{varianteId} ou PUT /api/carrinho/cupom");
            return;
        }

        try {
            CorpoJson corpo = CorpoJson.ler(req);
            Integer quantidade = corpo.inteiro("quantidade");
            Boolean selecionado = corpo.tem("selecionado") ? corpo.booleano("selecionado", true) : null;

            if (quantidade == null && selecionado == null) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Informe a quantidade ou a marcacao do item");
                return;
            }

            Carrinho carrinho = carrinhoDAO.obterOuCriar(usuarioId);

            // Quantidade zero ou negativa e o jeito natural de "tirar da sacola".
            if (quantidade != null && quantidade <= 0) {
                carrinhoDAO.removerItem(carrinho.getId(), varianteId);
                Resposta.ok(resp, carrinhoService.carregar(usuarioId));
                return;
            }

            if (quantidade != null) {
                ProdutoVariante variante = produtoDAO.obterVariante(varianteId);
                if (variante == null) {
                    Resposta.erroNaoEncontrado(resp, "Volume nao encontrado");
                    return;
                }
                if (quantidade > variante.getQuantidadeEstoque()) {
                    Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                            "Estoque insuficiente: disponivel " + variante.getQuantidadeEstoque());
                    return;
                }
            }

            if (!carrinhoDAO.atualizarItem(carrinho.getId(), varianteId, quantidade, selecionado)) {
                Resposta.erroNaoEncontrado(resp, "Este volume nao esta na sacola");
                return;
            }

            Resposta.ok(resp, carrinhoService.carregar(usuarioId));

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        int usuarioId = Sessao.usuarioId(req);
        Carrinho carrinho = carrinhoDAO.obterOuCriar(usuarioId);
        String path = req.getPathInfo();

        if (path != null && path.equals("/cupom")) {
            // A resposta e a sacola sem o desconto: o front desenha os valores novos.
            Resposta.ok(resp, carrinhoService.removerCupom(usuarioId));
            return;
        }

        if (path == null || path.equals("/")) {
            carrinhoDAO.limpar(carrinho.getId());
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
            return;
        }

        Integer varianteId = varianteIdDaRota(path);
        if (varianteId == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Identificador invalido na URL");
            return;
        }

        if (carrinhoDAO.removerItem(carrinho.getId(), varianteId)) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            Resposta.erroNaoEncontrado(resp, "Este volume nao esta na sacola");
        }
    }

    private void aplicarCupom(HttpServletRequest req, HttpServletResponse resp, int usuarioId)
            throws IOException {
        try {
            CorpoJson corpo = CorpoJson.ler(req);
            String codigo = corpo.textoObrigatorio("codigo");
            Resposta.ok(resp, carrinhoService.aplicarCupom(usuarioId, codigo));
        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (CarrinhoService.CupomInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    /** Extrai o varianteId de uma rota tipo "/itens/7". */
    private Integer varianteIdDaRota(String path) {
        if (path == null || !path.startsWith(PREFIXO_ITENS)) {
            return null;
        }
        try {
            return Integer.parseInt(path.substring(PREFIXO_ITENS.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

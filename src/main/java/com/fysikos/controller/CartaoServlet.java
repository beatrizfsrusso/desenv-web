package com.fysikos.controller;

import com.fysikos.dao.CartaoDAO;
import com.fysikos.model.Cartao;
import com.fysikos.util.CorpoInvalidoException;
import com.fysikos.util.CorpoJson;
import com.fysikos.util.Sessao;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Cartoes salvos do usuario (bandeira, ultimos digitos, titular e validade).
 *
 * Como no endereco, o usuarioId nunca vem do corpo: e sempre o da sessao, para que
 * ninguem cadastre cartao em nome de outro.
 *
 *   GET    /api/cartoes          cartoes do usuario logado
 *   POST   /api/cartoes          salva um cartao para o usuario logado
 *   DELETE /api/cartoes/{id}     dono ou administrador
 */
@WebServlet("/api/cartoes/*")
public class CartaoServlet extends HttpServlet {

    private final CartaoDAO cartaoDAO = new CartaoDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();

        if (path == null || path.equals("/")) {
            Resposta.ok(resp, cartaoDAO.obterPorUsuario(Sessao.usuarioId(req)));
            return;
        }

        Integer id = idDaRota(path);
        if (id == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Identificador invalido na URL");
            return;
        }

        Cartao cartao = cartaoDAO.obterPorId(id);
        if (cartao == null || !podeAcessar(req, cartao.getUsuarioId())) {
            Resposta.erroNaoEncontrado(resp, "Cartao nao encontrado");
            return;
        }
        Resposta.ok(resp, cartao);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            CorpoJson corpo = CorpoJson.ler(req);

            Cartao cartao = new Cartao();
            cartao.setUsuarioId(Sessao.usuarioId(req));
            cartao.setBandeira(corpo.textoObrigatorio("bandeira"));
            cartao.setUltimosDigitos(corpo.textoObrigatorio("ultimosDigitos"));
            cartao.setTitular(corpo.textoObrigatorio("titular"));
            cartao.setValidade(corpo.textoObrigatorio("validade"));

            cartaoDAO.inserir(cartao);
            Resposta.criado(resp, cartao);

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer id = idDaRota(req.getPathInfo());
        if (id == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Informe o id do cartao na URL");
            return;
        }

        Cartao cartao = cartaoDAO.obterPorId(id);
        if (cartao == null || !podeAcessar(req, cartao.getUsuarioId())) {
            Resposta.erroNaoEncontrado(resp, "Cartao nao encontrado");
            return;
        }

        cartaoDAO.remover(id);
        resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private boolean podeAcessar(HttpServletRequest req, int donoId) {
        Integer usuarioId = Sessao.usuarioId(req);
        return Sessao.administrador(req) || (usuarioId != null && usuarioId == donoId);
    }

    private Integer idDaRota(String path) {
        if (path == null || path.length() < 2) {
            return null;
        }
        try {
            return Integer.parseInt(path.substring(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

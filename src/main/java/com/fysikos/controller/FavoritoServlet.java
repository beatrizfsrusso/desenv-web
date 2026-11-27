package com.fysikos.controller;

import com.fysikos.dao.FavoritoDAO;
import com.fysikos.dao.ProdutoDAO;
import com.fysikos.model.Produto;
import com.fysikos.util.CorpoInvalidoException;
import com.fysikos.util.CorpoJson;
import com.fysikos.util.Sessao;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Favoritos do usuario logado. Exige sessao (o AutenticacaoFilter nao trata
 * /api/favoritos como publico), mas qualquer perfil pode favoritar.
 *
 *   GET    /api/favoritos           produtos favoritados
 *   POST   /api/favoritos           {produtoId}
 *   DELETE /api/favoritos/{produtoId}
 */
@WebServlet("/api/favoritos/*")
public class FavoritoServlet extends HttpServlet {

    private final FavoritoDAO favoritoDAO = new FavoritoDAO();
    private final ProdutoDAO produtoDAO = new ProdutoDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        List<Produto> produtos = new ArrayList<>();
        for (int produtoId : favoritoDAO.obterProdutoIds(Sessao.usuarioId(req))) {
            Produto produto = produtoDAO.obterPorId(produtoId);
            if (produto != null) {
                produtos.add(produto);
            }
        }
        Resposta.ok(resp, produtos);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            CorpoJson corpo = CorpoJson.ler(req);
            int produtoId = corpo.inteiroObrigatorio("produtoId");

            if (produtoDAO.obterPorId(produtoId) == null) {
                Resposta.erroNaoEncontrado(resp, "Produto nao encontrado");
                return;
            }

            favoritoDAO.adicionar(Sessao.usuarioId(req), produtoId);
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer produtoId = idDaRota(req.getPathInfo());
        if (produtoId == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Identificador invalido na URL");
            return;
        }

        if (favoritoDAO.remover(Sessao.usuarioId(req), produtoId)) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            Resposta.erroNaoEncontrado(resp, "Produto nao esta nos favoritos");
        }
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

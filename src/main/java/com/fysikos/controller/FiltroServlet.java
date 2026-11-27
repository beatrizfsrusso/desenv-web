package com.fysikos.controller;

import com.fysikos.dao.FiltroDAO;
import com.fysikos.util.CorpoInvalidoException;
import com.fysikos.util.CorpoJson;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Filtros por caracteristica (grupos e opcoes). A leitura e publica (a busca da
 * loja usa os grupos); a escrita e restrita a administradores pelo AutenticacaoFilter.
 *
 *   GET    /api/filtros                        grupos com opcoes
 *   POST   /api/filtros                        {nome} cria grupo
 *   PUT    /api/filtros/{id}                   {nome} renomeia grupo
 *   DELETE /api/filtros/{id}                   remove grupo
 *   POST   /api/filtros/{id}/opcoes            {label} cria opcao
 *   DELETE /api/filtros/{grupoId}/opcoes/{id}  remove opcao
 */
@WebServlet("/api/filtros/*")
public class FiltroServlet extends HttpServlet {

    private final FiltroDAO filtroDAO = new FiltroDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Resposta.ok(resp, filtroDAO.obterTodos());
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer grupoId = grupoIdDeOpcoes(req.getPathInfo());
        if (grupoId != null) {
            adicionarOpcao(req, resp, grupoId);
            return;
        }
        criarGrupo(req, resp);
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer id = idDaRota(req.getPathInfo());
        if (id == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Informe o id do grupo na URL");
            return;
        }

        try {
            CorpoJson corpo = CorpoJson.ler(req);
            if (!filtroDAO.atualizarGrupo(id, corpo.textoObrigatorio("nome"))) {
                Resposta.erroNaoEncontrado(resp, "Grupo de filtro nao encontrado");
                return;
            }
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        int[] grupoOpcao = grupoOpcaoDaRota(req.getPathInfo());
        if (grupoOpcao != null) {
            if (filtroDAO.removerOpcao(grupoOpcao[1])) {
                resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
            } else {
                Resposta.erroNaoEncontrado(resp, "Opcao de filtro nao encontrada");
            }
            return;
        }

        Integer id = idDaRota(req.getPathInfo());
        if (id == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Identificador invalido na URL");
            return;
        }
        if (filtroDAO.removerGrupo(id)) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            Resposta.erroNaoEncontrado(resp, "Grupo de filtro nao encontrado");
        }
    }

    private void criarGrupo(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            CorpoJson corpo = CorpoJson.ler(req);
            Resposta.criado(resp, filtroDAO.inserirGrupo(corpo.textoObrigatorio("nome")));
        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    private void adicionarOpcao(HttpServletRequest req, HttpServletResponse resp, int grupoId) throws IOException {
        try {
            CorpoJson corpo = CorpoJson.ler(req);
            Resposta.criado(resp, filtroDAO.inserirOpcao(grupoId, corpo.textoObrigatorio("label")));
        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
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

    /** "/{id}/opcoes" -> id, ou null. */
    private Integer grupoIdDeOpcoes(String path) {
        if (path == null) {
            return null;
        }
        String[] partes = path.split("/");
        if (partes.length == 3 && "opcoes".equals(partes[2])) {
            try {
                return Integer.parseInt(partes[1]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** "/{grupoId}/opcoes/{opcaoId}" -> [grupoId, opcaoId], ou null. */
    private int[] grupoOpcaoDaRota(String path) {
        if (path == null) {
            return null;
        }
        String[] partes = path.split("/");
        if (partes.length == 4 && "opcoes".equals(partes[2])) {
            try {
                return new int[]{Integer.parseInt(partes[1]), Integer.parseInt(partes[3])};
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}

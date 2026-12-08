package com.fysikos.controller;

import com.fysikos.dao.ConfiguracaoDAO;
import com.fysikos.util.CorpoInvalidoException;
import com.fysikos.util.CorpoJson;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Map;

/**
 * Configuracao chave/valor da loja.
 *
 *   GET  /api/configuracao        aberto: o front lida com tudo em bloco, inclusive para visitante
 *   PUT  /api/configuracao        administrador: grava uma ou mais chaves
 *
 * O GET devolve o mapa achatado ({"frete_gratis_acima": "80", ...}), que e exatamente
 * o formato que o `useConfig` do front espera.
 */
@WebServlet("/api/configuracao/*")
public class ConfiguracaoServlet extends HttpServlet {

    private final ConfiguracaoDAO configuracaoDAO = new ConfiguracaoDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Resposta.ok(resp, configuracaoDAO.obterTodas());
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            CorpoJson corpo = CorpoJson.ler(req);

            // Aceita tanto {"chave": "valor", ...} quanto {"chave": "x", "valor": "y"}.
            if (corpo.tem("chave") && corpo.tem("valor")) {
                configuracaoDAO.gravar(corpo.textoObrigatorio("chave"), corpo.textoObrigatorio("valor"));
            } else {
                for (Map.Entry<String, String> campo : corpo.comoTexto().entrySet()) {
                    configuracaoDAO.gravar(campo.getKey(), campo.getValue());
                }
            }

            Resposta.ok(resp, configuracaoDAO.obterTodas());

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }
}

package com.fysikos.controller;

import com.fysikos.dao.ImagemProdutoDAO;
import com.fysikos.dao.ProdutoDAO;
import com.fysikos.model.ImagemProduto;
import com.fysikos.util.CorpoInvalidoException;
import com.fysikos.util.CorpoJson;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Fotos de produto.
 *
 *   GET    /api/imagens?produtoId=N     fotos do produto
 *   POST   /api/imagens/upload          sobe o arquivo em si e devolve {caminho}
 *   POST   /api/imagens                 registra uma foto que ja tem caminho conhecido
 *   DELETE /api/imagens/{id}            remove o registro da foto
 *
 * O upload recebe o ARQUIVO CRU no corpo (o painel manda o File direto, sem
 * multipart) e grava em `uploads/` dentro do webapp, devolvendo o caminho
 * publico que o front usa para exibir a foto. Com o servidor rodando por
 * `mvn jetty:run` o webapp e uma pasta de verdade, entao `getRealPath` aponta
 * para `src/main/webapp` e o arquivo ja sai servido dali.
 *
 * A rota e /api/imagens em vez de /api/produtos/{id}/imagens para nao colidir
 * com o mapeamento /api/produtos/* do ProdutoServlet.
 *
 * Escrita restrita a administradores pelo AutenticacaoFilter.
 */
@WebServlet("/api/imagens/*")
public class ImagemProdutoServlet extends HttpServlet {

    private static final String ROTA_UPLOAD = "/upload";
    private static final String PASTA_UPLOADS = "uploads";
    /** Teto do upload: foto de produto maior que isso e engano, nao arquivo. */
    private static final int TAMANHO_MAXIMO_BYTES = 5 * 1024 * 1024;

    private final ImagemProdutoDAO imagemDAO = new ImagemProdutoDAO();
    private final ProdutoDAO produtoDAO = new ProdutoDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String produtoId = req.getParameter("produtoId");
        if (produtoId == null || produtoId.isBlank()) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Parametro produtoId e obrigatorio");
            return;
        }

        try {
            Resposta.ok(resp, imagemDAO.obterPorProduto(Integer.parseInt(produtoId)));
        } catch (NumberFormatException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "produtoId deve ser um numero inteiro");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (ROTA_UPLOAD.equals(req.getPathInfo())) {
            subirArquivo(req, resp);
            return;
        }

        try {
            CorpoJson corpo = CorpoJson.ler(req);

            int produtoId = corpo.inteiroObrigatorio("produtoId");
            if (produtoDAO.obterPorId(produtoId) == null) {
                Resposta.erroNaoEncontrado(resp, "Produto nao encontrado");
                return;
            }

            ImagemProduto imagem = new ImagemProduto();
            imagem.setProdutoId(produtoId);
            imagem.setCaminho(corpo.textoObrigatorio("caminho"));
            imagem.setPrincipal(corpo.booleano("principal", false));

            imagemDAO.inserir(imagem);
            Resposta.criado(resp, imagem);

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();
        if (path == null || path.length() < 2) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Informe o id da imagem na URL");
            return;
        }

        int id;
        try {
            id = Integer.parseInt(path.substring(1));
        } catch (NumberFormatException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Identificador invalido na URL");
            return;
        }

        if (imagemDAO.remover(id)) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            Resposta.erroNaoEncontrado(resp, "Imagem nao encontrada");
        }
    }

    private void subirArquivo(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String tipo = req.getContentType();
        String extensao = extensaoDe(tipo);
        if (extensao == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Formato de imagem nao suportado: aceite png, jpg, webp ou gif");
            return;
        }

        byte[] conteudo = req.getInputStream().readAllBytes();
        if (conteudo.length == 0) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "O arquivo enviado esta vazio");
            return;
        }
        if (conteudo.length > TAMANHO_MAXIMO_BYTES) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "A imagem passa do limite de " + (TAMANHO_MAXIMO_BYTES / (1024 * 1024)) + " MB");
            return;
        }

        String nome = UUID.randomUUID() + "." + extensao;
        Path destino = pastaDeUploads(req).resolve(nome);
        Files.createDirectories(destino.getParent());
        Files.write(destino, conteudo);

        // O front resolve este caminho contra a raiz do back (e nao contra /api).
        Resposta.criado(resp, Map.of("caminho", "/" + PASTA_UPLOADS + "/" + nome));
    }

    /**
     * Onde os arquivos sobem: a raiz do webapp, que e o diretorio servido como
     * estatico. Num webapp empacotado (sem pasta no disco) nao ha como gravar
     * ali e o upload falha com 500 -- para isso o lugar seria um outro
     * repositorio de arquivos.
     */
    private Path pastaDeUploads(HttpServletRequest req) throws IOException {
        String raiz = req.getServletContext().getRealPath("/");
        if (raiz == null) {
            throw new IOException("O webapp nao esta em disco, sem lugar para gravar o arquivo");
        }
        return Path.of(raiz, PASTA_UPLOADS);
    }

    /** Extensao do arquivo a partir do Content-Type, ou null se nao for imagem aceita. */
    private String extensaoDe(String contentType) {
        if (contentType == null) {
            return null;
        }
        String tipo = contentType.toLowerCase(Locale.ROOT).split(";")[0].trim();
        if (!tipo.startsWith("image/")) {
            return null;
        }
        return switch (tipo.substring("image/".length())) {
            case "jpeg", "jpg" -> "jpg";
            case "png" -> "png";
            case "webp" -> "webp";
            case "gif" -> "gif";
            default -> null;
        };
    }
}

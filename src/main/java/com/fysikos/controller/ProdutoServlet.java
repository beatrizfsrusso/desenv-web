package com.fysikos.controller;

import com.fysikos.dao.CategoriaDAO;
import com.fysikos.dao.ProdutoDAO;
import com.fysikos.model.Produto;
import com.fysikos.model.ProdutoVariante;
import com.fysikos.util.CorpoInvalidoException;
import com.fysikos.util.CorpoJson;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Catalogo de produtos. A leitura e publica (o front lista sem exigir login);
 * criar, alterar e remover sao restritos a administradores pelo
 * AutenticacaoFilter.
 *
 * O painel trata preco e estoque como coisa de CADA VOLUME: o produto guarda
 * nome, descricao, categoria, filtros e fotos, e cada variante tem o seu preco,
 * promocao, SKU e estoque. Por isso preco/quantidadeEstoque no nivel do produto
 * sao derivados da primeira variante quando o corpo nao os traz.
 *
 * Rotas:
 *   GET    /api/produtos?busca=...&categoriaId=...
 *   GET    /api/produtos/{id}
 *   POST   /api/produtos                              {nome, ..., variantes: [...]}
 *   POST   /api/produtos/{id}/variantes               {volume, preco, ...}
 *   PUT    /api/produtos/{id}                         {nome, ..., imagens, opcoes}
 *   PUT    /api/produtos/{id}/variantes/{varianteId}  {preco} (ajuste rapido do painel)
 *   DELETE /api/produtos/{id}                         exclusao logica (sai da loja, mantem o historico)
 *   DELETE /api/produtos/{id}/variantes/{varianteId}
 */
@WebServlet("/api/produtos/*")
public class ProdutoServlet extends HttpServlet {

    private final ProdutoDAO produtoDAO = new ProdutoDAO();
    private final CategoriaDAO categoriaDAO = new CategoriaDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();

        if (path == null || path.equals("/")) {
            String busca = req.getParameter("busca");
            String categoriaId = req.getParameter("categoriaId");

            List<Produto> produtos;
            try {
                if (busca != null && !busca.isBlank()) {
                    produtos = produtoDAO.buscarPorNome(busca.trim());
                } else if (categoriaId != null && !categoriaId.isBlank()) {
                    produtos = produtoDAO.obterPorCategoria(Integer.parseInt(categoriaId));
                } else {
                    produtos = produtoDAO.obterTodos();
                }
            } catch (NumberFormatException e) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "categoriaId deve ser um numero inteiro");
                return;
            }

            Resposta.ok(resp, produtos);
            return;
        }

        Integer id = idDaRota(path);
        if (id == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Identificador invalido na URL");
            return;
        }

        Produto produto = produtoDAO.obterPorId(id);
        if (produto == null) {
            Resposta.erroNaoEncontrado(resp, "Produto nao encontrado");
            return;
        }
        Resposta.ok(resp, produto);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Integer produtoId = idDeVariantes(req.getPathInfo());
        if (produtoId != null) {
            adicionarVariante(req, resp, produtoId);
            return;
        }

        Integer id = idDaRota(req.getPathInfo());
        if (id != null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Use POST /api/produtos/{id}/variantes para criar um volume");
            return;
        }

        criar(req, resp);
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        int[] varianteDaRota = produtoIdEVarianteId(req.getPathInfo());
        if (varianteDaRota != null) {
            atualizarVariante(req, resp, varianteDaRota[0], varianteDaRota[1]);
            return;
        }

        if (idDeVariantes(req.getPathInfo()) != null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Use PUT /api/produtos/{id}/variantes/{varianteId} para alterar um volume");
            return;
        }

        Integer id = idDaRota(req.getPathInfo());
        if (id == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Informe o id do produto na URL");
            return;
        }

        Produto produto = produtoDAO.obterPorId(id);
        if (produto == null) {
            Resposta.erroNaoEncontrado(resp, "Produto nao encontrado");
            return;
        }

        try {
            CorpoJson corpo = CorpoJson.ler(req);
            if (corpo.tem("categoriaId")) {
                produto.setCategoriaId(corpo.inteiroObrigatorio("categoriaId"));
            }
            if (corpo.tem("nome")) {
                produto.setNome(corpo.textoObrigatorio("nome"));
            }
            if (corpo.tem("descricao")) {
                produto.setDescricao(corpo.textoObrigatorio("descricao"));
            }
            if (corpo.tem("preco")) {
                produto.setPreco(corpo.decimalObrigatorio("preco"));
            }
            if (corpo.tem("quantidadeEstoque")) {
                produto.setQuantidadeEstoque(corpo.inteiroObrigatorio("quantidadeEstoque"));
            }
            if (corpo.tem("ativo")) {
                produto.setAtivo(corpo.booleano("ativo", produto.isAtivo()));
            }
            if (corpo.tem("modoUso")) {
                produto.setModoUso(corpo.texto("modoUso"));
            }
            if (corpo.tem("ingredientes")) {
                produto.setIngredientes(corpo.texto("ingredientes"));
            }
            if (corpo.tem("sustentabilidade")) {
                produto.setSustentabilidade(corpo.texto("sustentabilidade"));
            }
            if (corpo.tem("opcoes")) {
                produto.setOpcoes(corpo.listaDeInteiros("opcoes"));
            }

            String erro = validar(produto);
            if (erro != null) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, erro);
                return;
            }

            produtoDAO.atualizar(produto, caminhosDeImagens(corpo));
            Resposta.ok(resp, produto);

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        int[] varianteDaRota = produtoIdEVarianteId(req.getPathInfo());
        if (varianteDaRota != null) {
            removerVariante(resp, varianteDaRota[1]);
            return;
        }

        if (idDeVariantes(req.getPathInfo()) != null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Informe o id do volume na URL: /api/produtos/{id}/variantes/{varianteId}");
            return;
        }

        Integer id = idDaRota(req.getPathInfo());
        if (id == null) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, "Informe o id do produto na URL");
            return;
        }

        if (produtoDAO.remover(id)) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            Resposta.erroNaoEncontrado(resp, "Produto nao encontrado");
        }
    }

    private void criar(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            CorpoJson corpo = CorpoJson.ler(req);

            Produto produto = new Produto();
            produto.setCategoriaId(corpo.inteiroObrigatorio("categoriaId"));
            produto.setNome(corpo.textoObrigatorio("nome"));
            produto.setDescricao(corpo.textoObrigatorio("descricao"));
            produto.setAtivo(corpo.booleano("ativo", true));
            produto.setModoUso(corpo.texto("modoUso"));
            produto.setIngredientes(corpo.texto("ingredientes"));
            produto.setSustentabilidade(corpo.texto("sustentabilidade"));
            if (corpo.tem("opcoes")) {
                produto.setOpcoes(corpo.listaDeInteiros("opcoes"));
            }

            List<ProdutoVariante> variantes = variantesDoCorpo(corpo);
            if (variantes.isEmpty()) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Informe ao menos um volume (variantes) com preco maior que zero");
                return;
            }

            // Sem preco/estoque no nivel do produto, eles espelham o primeiro volume;
            // e a mesma regra que o DAO reaplica depois de gravar as variantes.
            ProdutoVariante principal = variantes.get(0);
            produto.setPreco(corpo.tem("preco") ? corpo.decimalObrigatorio("preco") : principal.getPreco());
            produto.setQuantidadeEstoque(corpo.tem("quantidadeEstoque")
                    ? corpo.inteiroObrigatorio("quantidadeEstoque")
                    : principal.getQuantidadeEstoque());

            String erro = validar(produto);
            if (erro != null) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, erro);
                return;
            }

            produtoDAO.inserir(produto, variantes, caminhosDeImagens(corpo));
            Resposta.criado(resp, produtoDAO.obterPorId(produto.getId()));

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    private void adicionarVariante(HttpServletRequest req, HttpServletResponse resp, int produtoId)
            throws IOException {
        if (produtoDAO.obterPorId(produtoId) == null) {
            Resposta.erroNaoEncontrado(resp, "Produto nao encontrado");
            return;
        }

        try {
            CorpoJson corpo = CorpoJson.ler(req);
            ProdutoVariante variante = new ProdutoVariante();
            variante.setProdutoId(produtoId);
            variante.setVolume(corpo.textoObrigatorio("volume"));
            variante.setPreco(corpo.decimalObrigatorio("preco"));
            variante.setPrecoPromocional(corpo.tem("precoPromocional")
                    ? corpo.decimalObrigatorio("precoPromocional")
                    : null);
            variante.setSku(corpo.texto("sku"));
            variante.setQuantidadeEstoque(corpo.inteiro("quantidadeEstoque") == null
                    ? 0
                    : corpo.inteiroObrigatorio("quantidadeEstoque"));

            String erro = validarVariante(variante);
            if (erro != null) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, erro);
                return;
            }

            produtoDAO.inserirVariante(variante);
            Resposta.criado(resp, produtoDAO.obterPorId(produtoId));

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    private void atualizarVariante(HttpServletRequest req, HttpServletResponse resp, int produtoId,
                                   int varianteId) throws IOException {
        ProdutoVariante variante = produtoDAO.obterVariante(varianteId);
        if (variante == null || variante.getProdutoId() != produtoId) {
            Resposta.erroNaoEncontrado(resp, "Volume nao encontrado");
            return;
        }

        try {
            CorpoJson corpo = CorpoJson.ler(req);
            if (corpo.tem("volume")) {
                variante.setVolume(corpo.textoObrigatorio("volume"));
            }
            if (corpo.tem("preco")) {
                variante.setPreco(corpo.decimalObrigatorio("preco"));
            }
            if (corpo.enviado("precoPromocional")) {
                // "enviado" e nao "tem": precoPromocional null chega para APAGAR
                // a promocao; com "tem" o campo seria ignorado e o preco antigo ficaria.
                variante.setPrecoPromocional(corpo.decimal("precoPromocional"));
            }
            if (corpo.tem("sku")) {
                variante.setSku(corpo.texto("sku"));
            }
            if (corpo.tem("quantidadeEstoque")) {
                variante.setQuantidadeEstoque(corpo.inteiroObrigatorio("quantidadeEstoque"));
            }

            String erro = validarVariante(variante);
            if (erro != null) {
                Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, erro);
                return;
            }

            produtoDAO.atualizarVariante(variante);
            Resposta.ok(resp, produtoDAO.obterPorId(produtoId));

        } catch (CorpoInvalidoException e) {
            Resposta.erro(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    private void removerVariante(HttpServletResponse resp, int varianteId) throws IOException {
        ProdutoVariante variante = produtoDAO.obterVariante(varianteId);
        if (variante == null) {
            Resposta.erroNaoEncontrado(resp, "Volume nao encontrado");
            return;
        }

        // Apagar um volume ja vendido quebraria o historico: o item do pedido
        // aponta para ele. O mesmo cuidado que ja existe com endereco em pedido.
        if (produtoDAO.varianteJaVendida(varianteId)) {
            Resposta.erro(resp, HttpServletResponse.SC_CONFLICT,
                    "Este volume ja foi vendido e nao pode ser excluido");
            return;
        }

        if (produtoDAO.removerVariante(varianteId)) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            Resposta.erroNaoEncontrado(resp, "Volume nao encontrado");
        }
    }

    /** Devolve a mensagem de erro, ou null se o produto estiver valido. */
    private String validar(Produto produto) {
        if (produto.getNome() == null || produto.getNome().isBlank()) {
            return "O nome do produto e obrigatorio";
        }
        if (produto.getDescricao() == null || produto.getDescricao().isBlank()) {
            return "A descricao do produto e obrigatoria";
        }
        if (produto.getPreco() == null || produto.getPreco().signum() <= 0) {
            return "O preco deve ser maior que zero";
        }
        if (produto.getQuantidadeEstoque() < 0) {
            return "A quantidade em estoque nao pode ser negativa";
        }
        if (categoriaDAO.obterPorId(produto.getCategoriaId()) == null) {
            return "Categoria inexistente: " + produto.getCategoriaId();
        }
        return null;
    }

    private String validarVariante(ProdutoVariante variante) {
        if (variante.getVolume() == null || variante.getVolume().isBlank()) {
            return "O volume e obrigatorio";
        }
        if (variante.getPreco() == null || variante.getPreco().signum() <= 0) {
            return "O preco do volume deve ser maior que zero";
        }
        if (variante.getPrecoPromocional() != null
                && variante.getPrecoPromocional().compareTo(variante.getPreco()) >= 0) {
            return "O preco promocional deve ser menor que o preco";
        }
        if (variante.getQuantidadeEstoque() < 0) {
            return "A quantidade em estoque nao pode ser negativa";
        }
        return null;
    }

    private List<ProdutoVariante> variantesDoCorpo(CorpoJson corpo) throws CorpoInvalidoException {
        List<ProdutoVariante> variantes = new ArrayList<>();
        for (CorpoJson item : corpo.lista("variantes")) {
            ProdutoVariante variante = new ProdutoVariante();
            variante.setVolume(item.textoObrigatorio("volume"));
            variante.setPreco(item.decimalObrigatorio("preco"));
            variante.setPrecoPromocional(item.tem("precoPromocional")
                    ? item.decimalObrigatorio("precoPromocional")
                    : null);
            variante.setSku(item.texto("sku"));
            Integer estoque = item.inteiro("quantidadeEstoque");
            variante.setQuantidadeEstoque(estoque == null ? 0 : estoque);

            String erro = validarVariante(variante);
            if (erro != null) {
                throw new CorpoInvalidoException("Volume " + variante.getVolume() + ": " + erro);
            }
            variantes.add(variante);
        }
        return variantes;
    }

    /**
     * Caminhos das fotos do corpo ({"imagens": [{"caminho": "/..."}]}). Devolve
     * null quando o campo nao veio, para nao mexer nas fotos que ja estao la.
     */
    private List<String> caminhosDeImagens(CorpoJson corpo) throws CorpoInvalidoException {
        if (!corpo.tem("imagens")) {
            return null;
        }
        List<String> caminhos = new ArrayList<>();
        for (CorpoJson imagem : corpo.lista("imagens")) {
            String caminho = imagem.texto("caminho");
            if (caminho != null && !caminho.isBlank()) {
                caminhos.add(caminho.trim());
            }
        }
        return caminhos;
    }

    /** Primeiro segmento da rota, quando for numero ("/{id}", "/{id}/variantes", ...). */
    private Integer idDaRota(String path) {
        if (path == null || path.length() < 2) {
            return null;
        }
        try {
            return Integer.parseInt(path.substring(1).split("/")[0]);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** "/{produtoId}/variantes" -> produtoId, ou null. */
    private Integer idDeVariantes(String path) {
        if (path == null) {
            return null;
        }
        String[] partes = path.substring(1).split("/");
        if (partes.length == 2 && "variantes".equals(partes[1])) {
            try {
                return Integer.parseInt(partes[0]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** "/{produtoId}/variantes/{varianteId}" -> [produtoId, varianteId], ou null. */
    private int[] produtoIdEVarianteId(String path) {
        if (path == null || path.length() < 2) {
            return null;
        }
        String[] partes = path.substring(1).split("/");
        if (partes.length == 3 && "variantes".equals(partes[1])) {
            try {
                return new int[]{Integer.parseInt(partes[0]), Integer.parseInt(partes[2])};
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}

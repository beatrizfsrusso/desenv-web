package com.fysikos.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Leitura do corpo JSON com validacao. Cada campo obrigatorio ausente ou
 * invalido vira uma {@link CorpoInvalidoException} com mensagem em portugues,
 * que o servlet converte em 400.
 */
public class CorpoJson {

    private final JsonObject json;

    private CorpoJson(JsonObject json) {
        this.json = json;
    }

    public static CorpoJson ler(HttpServletRequest req) throws IOException, CorpoInvalidoException {
        try (Reader reader = req.getReader()) {
            JsonElement raiz = JsonParser.parseReader(reader);
            if (raiz == null || !raiz.isJsonObject()) {
                throw new CorpoInvalidoException("O corpo da requisicao deve ser um objeto JSON");
            }
            return new CorpoJson(raiz.getAsJsonObject());
        } catch (JsonSyntaxException e) {
            throw new CorpoInvalidoException("O corpo da requisicao nao e um JSON valido");
        }
    }

    public boolean tem(String campo) {
        JsonElement el = json.get(campo);
        return el != null && !el.isJsonNull();
    }

    /**
     * Campo presente no JSON mesmo quando o valor e null. Distingue "nao veio"
     * de "veio vazio" — e o que permite apagar um preco promocional com
     * "precoPromocional": null em vez de so ignorar o campo.
     */
    public boolean enviado(String campo) {
        return json.has(campo);
    }

    public String textoObrigatorio(String campo) throws CorpoInvalidoException {
        String valor = texto(campo);
        if (valor == null || valor.isBlank()) {
            throw new CorpoInvalidoException("Campo obrigatorio ausente: " + campo);
        }
        return valor.trim();
    }

    /** Devolve null quando o campo nao veio. */
    public String texto(String campo) {
        JsonElement el = json.get(campo);
        if (el == null || el.isJsonNull()) {
            return null;
        }
        try {
            return el.getAsString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    public int inteiroObrigatorio(String campo) throws CorpoInvalidoException {
        JsonElement el = json.get(campo);
        if (el == null || el.isJsonNull()) {
            throw new CorpoInvalidoException("Campo obrigatorio ausente: " + campo);
        }
        try {
            return el.getAsInt();
        } catch (NumberFormatException | UnsupportedOperationException e) {
            throw new CorpoInvalidoException("O campo " + campo + " deve ser um numero inteiro");
        }
    }

    public Integer inteiro(String campo) throws CorpoInvalidoException {
        if (!tem(campo)) {
            return null;
        }
        return inteiroObrigatorio(campo);
    }

    public BigDecimal decimalObrigatorio(String campo) throws CorpoInvalidoException {
        JsonElement el = json.get(campo);
        if (el == null || el.isJsonNull()) {
            throw new CorpoInvalidoException("Campo obrigatorio ausente: " + campo);
        }
        try {
            return el.getAsBigDecimal();
        } catch (NumberFormatException | UnsupportedOperationException e) {
            throw new CorpoInvalidoException("O campo " + campo + " deve ser um numero decimal");
        }
    }

    /** Devolve null quando o campo nao veio ou veio null. */
    public BigDecimal decimal(String campo) throws CorpoInvalidoException {
        if (!tem(campo)) {
            return null;
        }
        return decimalObrigatorio(campo);
    }

    public LocalDate dataObrigatoria(String campo) throws CorpoInvalidoException {
        String valor = textoObrigatorio(campo);
        try {
            return LocalDate.parse(valor);
        } catch (DateTimeParseException e) {
            throw new CorpoInvalidoException("O campo " + campo + " deve estar no formato AAAA-MM-DD");
        }
    }

    public boolean booleano(String campo, boolean padrao) {
        JsonElement el = json.get(campo);
        if (el == null || el.isJsonNull()) {
            return padrao;
        }
        try {
            return el.getAsBoolean();
        } catch (RuntimeException e) {
            return padrao;
        }
    }

    /** Todos os campos do corpo como nome -> texto, na ordem do JSON. */
    public Map<String, String> comoTexto() {
        Map<String, String> campos = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> campo : json.entrySet()) {
            JsonElement el = campo.getValue();
            if (el != null && !el.isJsonNull()) {
                campos.put(campo.getKey(), el.getAsString());
            }
        }
        return campos;
    }

    /**
     * Objetos de um campo que e uma lista de objetos JSON (ex.: "variantes",
     * "imagens"). Devolve lista vazia quando o campo nao vem ou nao e uma lista,
     * para o servlet tratar "nao mandou" e "mandou vazio" do mesmo jeito.
     */
    public List<CorpoJson> lista(String campo) {
        List<CorpoJson> itens = new ArrayList<>();
        JsonElement el = json.get(campo);
        if (el == null || !el.isJsonArray()) {
            return itens;
        }
        for (JsonElement item : el.getAsJsonArray()) {
            if (item.isJsonObject()) {
                itens.add(new CorpoJson(item.getAsJsonObject()));
            }
        }
        return itens;
    }

    /** Lista de numeros inteiros (ex.: "opcoes": [3, 7]). Ignora o que nao for numero. */
    public List<Integer> listaDeInteiros(String campo) throws CorpoInvalidoException {
        List<Integer> valores = new ArrayList<>();
        for (JsonElement el : elementosDe(campo)) {
            if (el == null || el.isJsonNull()) {
                continue;
            }
            try {
                valores.add(el.getAsInt());
            } catch (NumberFormatException | UnsupportedOperationException e) {
                throw new CorpoInvalidoException("O campo " + campo + " so aceita numeros inteiros");
            }
        }
        return valores;
    }

    /** Lista de textos (ex.: "imagens": ["/uploads/a.png"]). */
    public List<String> listaDeTextos(String campo) throws CorpoInvalidoException {
        List<String> valores = new ArrayList<>();
        for (JsonElement el : elementosDe(campo)) {
            if (el == null || el.isJsonNull()) {
                continue;
            }
            try {
                valores.add(el.getAsString().trim());
            } catch (RuntimeException e) {
                throw new CorpoInvalidoException("O campo " + campo + " so aceita textos");
            }
        }
        return valores;
    }

    private List<JsonElement> elementosDe(String campo) throws CorpoInvalidoException {
        JsonElement el = json.get(campo);
        if (el == null || el.isJsonNull()) {
            return List.of();
        }
        if (!el.isJsonArray()) {
            throw new CorpoInvalidoException("O campo " + campo + " deve ser uma lista");
        }
        return el.getAsJsonArray().asList();
    }
}

package com.fysikos.util;

/**
 * Normaliza dados de documento do cliente antes de irem para o banco.
 */
public class Documento {

    /**
     * CPF como fica guardado em usuario.cpf: so os digitos.
     *
     * O formulario manda o CPF ja com a mascara ("111.111.111-11"). Gravado assim,
     * o mesmo CPF digitado depois sem mascara ("11111111111") seria um valor
     * diferente para a coluna UNIQUE — dois cadastros com o mesmo CPF. Guardando
     * num formato unico, a coluna recusa a repeticao de verdade.
     *
     * @return null quando nao sobra digito nenhum, que e o mesmo caso de "nao
     *         informado". usuario.cpf aceita null, e dois nulls nao colidem na
     *         UNIQUE (duas colunas vazias colidiriam).
     */
    public static String cpf(String texto) {
        if (texto == null) {
            return null;
        }
        String digitos = texto.replaceAll("[^0-9]", "");
        return digitos.isEmpty() ? null : digitos;
    }
}

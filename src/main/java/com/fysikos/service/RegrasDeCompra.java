package com.fysikos.service;

import com.fysikos.model.Cupom;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * As contas da compra: frete, desconto do cupom e o total.
 *
 * Ficam aqui, e nao espalhadas, porque a sacola na tela e o checkout real
 * precisam chegar ao MESMO numero: o front mostra os valores que vieram do
 * carrinho e depois manda esse total para o backend conferir na hora de fechar
 * o pedido.
 */
public final class RegrasDeCompra {

    public static final String TIPO_DESCONTO_PERCENTUAL = "PERCENTUAL";
    /** Valor em reais. O nome segue o que os dados do banco usam. */
    public static final String TIPO_DESCONTO_FIXO = "VALOR_FIXO";

    /**
     * Frete fixo, gratis acima do limite. O limite e R$ 80, nao R$ 200: e a
     * regra que os pedidos de exemplo do banco seguem (o pedido de R$ 79,90
     * paga os R$ 15,00 de frete, os de valor maior nao).
     */
    private static final BigDecimal FRETE_PADRAO = new BigDecimal("15.00");
    private static final BigDecimal FRETE_GRATIS_ACIMA_DE = new BigDecimal("80.00");

    private RegrasDeCompra() {
    }

    public static BigDecimal fretePara(BigDecimal subtotal) {
        return subtotal.compareTo(FRETE_GRATIS_ACIMA_DE) >= 0 ? BigDecimal.ZERO : FRETE_PADRAO;
    }

    /** PERCENTUAL desconta uma fatia do subtotal; FIXO desconta um valor, sem passar do subtotal. */
    public static BigDecimal descontoPara(Cupom cupom, BigDecimal subtotal) {
        if (cupom == null) {
            return BigDecimal.ZERO;
        }
        if (TIPO_DESCONTO_PERCENTUAL.equalsIgnoreCase(cupom.getTipoDesconto())) {
            return subtotal.multiply(cupom.getValor())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        return cupom.getValor().min(subtotal);
    }

    public static BigDecimal totalPara(BigDecimal subtotal, BigDecimal frete, BigDecimal desconto) {
        BigDecimal total = subtotal.add(frete).subtract(desconto);
        return total.signum() < 0 ? BigDecimal.ZERO : total;
    }
}

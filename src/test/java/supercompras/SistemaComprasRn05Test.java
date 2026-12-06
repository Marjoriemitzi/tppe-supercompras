package supercompras;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;
import java.math.BigDecimal;

/**
 * RN-05: o total do mercado inclui o frete.
 * Itens mais baratos com frete alto perdem para itens mais caros com frete baixo.
 */
public class SistemaComprasRn05Test {

    @Test
    public void escolheMercadoDeMenorTotalQuandoOFreteInverteAOrdemDosItens() {
        MercadoFalso baratoNosItens = new MercadoFalso("barato-itens")
                .comPreco("LEI-0001", "9.00")
                .comFrete("2.00")
                .comProtocolo("PROT-BARATO");
        MercadoFalso caroNosItens = new MercadoFalso("caro-itens")
                .comPreco("LEI-0001", "10.00")
                .comFrete("0.00")
                .comProtocolo("PROT-CARO");

        SistemaCompras sistema = new SistemaCompras(
                List.of(baratoNosItens, caroNosItens),
                new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("caro-itens", resultado.getMercadoVencedor());
        assertEquals("PROT-CARO", resultado.getProtocolo());
    }
    
    @Test
    public void arredondaPrecoComHalfEvenNaSegundaCasaDecimal() {
        MercadoFalso mercado = new MercadoFalso("mercado-unico")
                .comPreco("LEI-0001", "0.125")
                .comFrete("0.00")
                .comProtocolo("PROT-1");

        SistemaCompras sistema = new SistemaCompras(
                List.of(mercado),
                new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals(2, resultado.getTotalLote().scale());
        assertEquals(0, new BigDecimal("0.12").compareTo(resultado.getTotalLote()));
    }
}
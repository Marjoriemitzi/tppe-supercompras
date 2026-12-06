package supercompras;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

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
}
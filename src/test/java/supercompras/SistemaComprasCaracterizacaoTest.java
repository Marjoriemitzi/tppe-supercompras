package supercompras;

import static org.junit.Assert.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;

/**
 * Testes de caracterizacao: registram o comportamento esperado do sistema
 * e sao atualizados quando uma regra de negocio substitui o legado.
 */
public class SistemaComprasCaracterizacaoTest {

    @Test
    public void legadoEscolheMercadoMaisBaratoNosItensEDivideFreteIgualmente() {
        MercadoFalso barato = new MercadoFalso("MercadoBarato")
                .comPreco("LEI-0001", "5.00")
                .comFrete("10.00")
                .comProtocolo("P-1");
        MercadoFalso caro = new MercadoFalso("MercadoCaro")
                .comPreco("LEI-0001", "8.00")
                .comFrete("0.00")
                .comProtocolo("P-2");

        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(caro, barato), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 3));

        ResultadoRodada res = sistema.fecharRodada();

        assertEquals("MercadoBarato", res.getMercadoVencedor());
        assertEquals("P-1", res.getProtocolo());
        assertEquals(2, res.getPedidos().size());
        assertEquals(2, repo.todosSalvos().size());
        assertEquals(0, new BigDecimal("5.00").compareTo(res.getPedidos().get(0).getFrete()));
        assertEquals(0, new BigDecimal("5.00").compareTo(res.getPedidos().get(1).getFrete()));
    }

    @Test
    public void rejeitaListaNulaComEntradaInvalidaConformeRN02() {
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(), repo);

        try {
            sistema.receberLista("ana", null);
            fail("Deveria lancar EntradaInvalidaException para lista nula");
        } catch (EntradaInvalidaException esperado) {
            assertTrue(sistema.listas.isEmpty());
        }
    }

    @Test
    public void rejeitaSegundaListaDoMesmoCompradorConformeRN02() {
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        try {
            sistema.receberLista("ana", Map.of("LEI-0001", 5));
            fail("Deveria lancar EntradaInvalidaException para comprador duplicado");
        } catch (EntradaInvalidaException esperado) {
            assertEquals(1, sistema.listas.size());
            assertEquals(Integer.valueOf(1), sistema.listas.get("ana").get("LEI-0001"));
        }
    }

    @Test
    public void legadoIgnoraMercadoQueFalhaNaCotacao() {
        MercadoFalso quebrado = new MercadoFalso("Quebrado")
                .falhandoNaCotacao(new MercadoIndisponivelException("fora do ar"));
        MercadoFalso saudavel = new MercadoFalso("Saudavel")
                .comPreco("LEI-0001", "4.00")
                .comFrete("0.00")
                .comProtocolo("P-OK");

        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(quebrado, saudavel), repo);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada res = sistema.fecharRodada();

        assertEquals("Saudavel", res.getMercadoVencedor());
        assertEquals("P-OK", res.getProtocolo());
    }
}
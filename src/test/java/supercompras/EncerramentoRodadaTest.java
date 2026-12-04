package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.Test;

public class EncerramentoRodadaTest {

    @Test
    public void deveEncerrarRodadaSalvarPedidosELimparListasPendentes() {
        MercadoFalso mercado = new MercadoFalso("Mercado Bairro")
                .comPreco("LEI-0001", "4.00")
                .comFrete("6.00")
                .comProtocolo("PROT-10");
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        sistema.receberLista("bia", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("Mercado Bairro", resultado.getMercadoVencedor());
        assertEquals("PROT-10", resultado.getProtocolo());
        assertEquals(2, resultado.getPedidos().size());
        assertEquals(2, repo.todosSalvos().size());
        assertTrue(sistema.listas.isEmpty());
    }
}

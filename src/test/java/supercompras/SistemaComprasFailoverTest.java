package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** RN-08 integrada: SistemaCompras faz fail-over para a próxima cotação válida mais barata. */
public class SistemaComprasFailoverTest {

    private static MercadoFalso barato() {
        return new MercadoFalso("Mercado Barato").comPreco("LEI-0001", "4.00").comFrete("2.00")
                .comProtocolo("PROT-BARATO");
    }

    private static MercadoFalso medio() {
        return new MercadoFalso("Mercado Medio").comPreco("LEI-0001", "5.00").comFrete("3.00")
                .comProtocolo("PROT-MEDIO");
    }

    private static MercadoFalso caro() {
        return new MercadoFalso("Mercado Caro").comPreco("LEI-0001", "9.00").comFrete("1.00")
                .comProtocolo("PROT-CARO");
    }

    @Test
    public void fechaRodadaNoSegundoMaisBaratoQuandoOMaisBaratoFalhaNaCompra() {
        MercadoFalso barato = barato().falhandoNaCompra(new MercadoIndisponivelException("fora do ar"));
        MercadoFalso medio = medio();
        MercadoFalso caro = caro();
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(caro, barato, medio), repo);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("Mercado Medio", resultado.getMercadoVencedor());
        assertEquals("PROT-MEDIO", resultado.getProtocolo());
        assertEquals(1, barato.getChamadasComprar());
        assertEquals(1, medio.getChamadasComprar());
        assertEquals("nunca compra de dois mercados", 0, caro.getChamadasComprar());
        assertTrue(sistema.listas.isEmpty());
        assertEquals(1, repo.todosSalvos().size());
    }

    @Test
    public void pedidosUsamPrecosEFreteDoMercadoQueAceitouACompra() {
        MercadoFalso barato = barato().comProtocolo("   ");
        MercadoFalso medio = medio();
        SistemaCompras sistema = new SistemaCompras(List.of(barato, medio), new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada resultado = sistema.fecharRodada();

        Pedido pedido = resultado.getPedidos().get(0);
        assertEquals("Mercado Medio", pedido.getMercado());
        assertEquals("PROT-MEDIO", pedido.getProtocolo());
        assertEquals(0, new BigDecimal("10.00").compareTo(pedido.getSubtotal()));
        assertEquals(0, new BigDecimal("3.00").compareTo(pedido.getFrete()));
    }

    @Test
    public void tentaCadaMercadoUmaVezEPreservaListasQuandoTodosFalham() {
        MercadoFalso barato = barato().comProtocolo(null);
        MercadoFalso medio = medio().falhandoNaCompra(new RuntimeException("bug"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(barato, medio), repo);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        assertThrows(CompraNaoRealizadaException.class, sistema::fecharRodada);

        assertEquals(1, barato.getChamadasComprar());
        assertEquals(1, medio.getChamadasComprar());
        assertEquals(1, sistema.listas.size());
        assertTrue(repo.todosSalvos().isEmpty());
    }
}
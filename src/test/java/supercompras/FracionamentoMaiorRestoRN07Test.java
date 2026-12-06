package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class FracionamentoMaiorRestoRN07Test {

    @Test
    public void deveEntregarUmCentavoAoCompradorDeMenorIdNoEmpateDeResto() {
        MercadoFalso mercado = new MercadoFalso("Mercado Maior Resto")
                .comPreco("LEI-0001", "0.015")
                .comFrete("0")
                .comProtocolo("PROT-R07");
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repositorio);

        sistema.receberLista("bia", Map.of("LEI-0001", 1));
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();
        List<Pedido> pedidos = resultado.getPedidos();

        assertEquals(List.of("ana", "bia"), pedidos.stream()
                .map(Pedido::getCompradorId)
                .toList());

        Pedido ana = pedidos.get(0);
        Pedido bia = pedidos.get(1);

        assertEquals(0, new BigDecimal("0.02").compareTo(ana.getValoresPorSku().get("LEI-0001")));
        assertEquals(0, new BigDecimal("0.01").compareTo(bia.getValoresPorSku().get("LEI-0001")));
        assertEquals(0, new BigDecimal("0.02").compareTo(ana.getSubtotal()));
        assertEquals(0, new BigDecimal("0.01").compareTo(bia.getSubtotal()));

        BigDecimal somaValores = ana.getValoresPorSku().get("LEI-0001")
                .add(bia.getValoresPorSku().get("LEI-0001"));
        assertEquals(0, new BigDecimal("0.03").compareTo(somaValores));

        BigDecimal somaTotais = ana.getTotal().add(bia.getTotal());
        assertEquals(0, new BigDecimal("0.03").compareTo(somaTotais));
        assertEquals(0, new BigDecimal("0.03").compareTo(resultado.getTotalLote()));

        assertEquals(2, ana.getValoresPorSku().get("LEI-0001").scale());
        assertEquals(2, bia.getValoresPorSku().get("LEI-0001").scale());
        assertEquals(2, ana.getSubtotal().scale());
        assertEquals(2, bia.getFrete().scale());
        assertEquals(2, resultado.getTotalLote().scale());

        assertTrue(BigDecimal.ZERO.setScale(2).compareTo(ana.getFrete()) == 0);
        assertTrue(BigDecimal.ZERO.setScale(2).compareTo(bia.getFrete()) == 0);
    }

    @Test
    public void deveRepartirFreteComPesosDeSubtotalAcimaDeInt() {
        MercadoFalso mercado = new MercadoFalso("Mercado Pesos Longos")
                .comPreco("LEI-0001", "1000000000.00")
                .comFrete("1.00")
                .comProtocolo("PROT-R07-LONGOS");
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repositorio);

        sistema.receberLista("bia", Map.of("LEI-0001", 3));
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();
        Pedido ana = resultado.getPedidos().get(0);
        Pedido bia = resultado.getPedidos().get(1);

        assertEquals(0, new BigDecimal("0.25").compareTo(ana.getFrete()));
        assertEquals(0, new BigDecimal("0.75").compareTo(bia.getFrete()));

        BigDecimal somaFretes = ana.getFrete().add(bia.getFrete());
        assertEquals(0, new BigDecimal("1.00").compareTo(somaFretes));
        assertEquals(0, new BigDecimal("4000000001.00").compareTo(resultado.getTotalLote()));
    }

    @Test
    public void deveRepartirLinhaGrandeSemEstouroAritmetico() {
        MercadoFalso mercado = new MercadoFalso("Mercado Linha Grande")
                .comPreco("LEI-0001", "10000000000000000.00")
                .comFrete("1.00")
                .comProtocolo("PROT-R07-GRANDE");
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repositorio);

        sistema.receberLista("bia", Map.of("LEI-0001", 3));
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();
        Pedido ana = resultado.getPedidos().get(0);
        Pedido bia = resultado.getPedidos().get(1);

        assertEquals(0, new BigDecimal("10000000000000000.00").compareTo(ana.getSubtotal()));
        assertEquals(0, new BigDecimal("30000000000000000.00").compareTo(bia.getSubtotal()));
        assertEquals(0, new BigDecimal("0.25").compareTo(ana.getFrete()));
        assertEquals(0, new BigDecimal("0.75").compareTo(bia.getFrete()));
        assertEquals(0, new BigDecimal("40000000000000001.00").compareTo(resultado.getTotalLote()));
    }

    @Test
    public void deveRepartirLinhaComCentavosAcimaDoLimiteLong() {
        MercadoFalso mercado = new MercadoFalso("Mercado Centavos Grandes")
                .comPreco("LEI-0001", "100000000000000000.00")
                .comFrete("0")
                .comProtocolo("PROT-R07-CENTAVOS-LONG");
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repositorio);

        sistema.receberLista("bia", Map.of("LEI-0001", 3));
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();
        Pedido ana = resultado.getPedidos().get(0);
        Pedido bia = resultado.getPedidos().get(1);

        assertEquals(0, new BigDecimal("100000000000000000.00").compareTo(ana.getSubtotal()));
        assertEquals(0, new BigDecimal("300000000000000000.00").compareTo(bia.getSubtotal()));
        assertEquals(0, new BigDecimal("400000000000000000.00").compareTo(resultado.getTotalLote()));

        assertEquals(2, ana.getSubtotal().scale());
        assertEquals(2, bia.getSubtotal().scale());
        assertEquals(2, resultado.getTotalLote().scale());
    }

    @Test
    public void deveSomarCorretamenteOsValoresDeVariosSkus() {
        MercadoFalso mercado = new MercadoFalso("Mercado Varios SKUs")
                .comPreco("LEI-0001", "0.015")
                .comPreco("ARR-0002", "1.005")
                .comFrete("0.03")
                .comProtocolo("PROT-R07-MULTI");
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repositorio);

        sistema.receberLista("bia", Map.of("LEI-0001", 3, "ARR-0002", 1));
        sistema.receberLista("ana", Map.of("LEI-0001", 1, "ARR-0002", 1));

        ResultadoRodada resultado = sistema.fecharRodada();
        Pedido ana = resultado.getPedidos().get(0);
        Pedido bia = resultado.getPedidos().get(1);

        BigDecimal somaValoresAna = ana.getValoresPorSku().values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal somaValoresBia = bia.getValoresPorSku().values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, ana.getSubtotal().compareTo(somaValoresAna));
        assertEquals(0, bia.getSubtotal().compareTo(somaValoresBia));

        BigDecimal somaSubtotais = ana.getSubtotal().add(bia.getSubtotal());
        BigDecimal somaFretes = ana.getFrete().add(bia.getFrete());
        BigDecimal somaTotais = ana.getTotal().add(bia.getTotal());

        assertEquals(0, somaSubtotais.compareTo(resultado.getTotalLote().subtract(somaFretes)));
        assertEquals(0, somaTotais.compareTo(resultado.getTotalLote()));

        assertEquals(2, ana.getSubtotal().scale());
        assertEquals(2, bia.getSubtotal().scale());
        assertEquals(2, ana.getFrete().scale());
        assertEquals(2, resultado.getTotalLote().scale());
    }

    @Test
    public void deveAtenderMenorCompradorNoEmpateDoFrete() {
        MercadoFalso mercado = new MercadoFalso("Mercado Empate Frete")
                .comPreco("LEI-0001", "1.00")
                .comFrete("0.01")
                .comProtocolo("PROT-R07-FRETE-EMPATE");
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repositorio);

        sistema.receberLista("carla", Map.of("LEI-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 1));
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();
        Pedido ana = resultado.getPedidos().get(0);
        Pedido bia = resultado.getPedidos().get(1);
        Pedido carla = resultado.getPedidos().get(2);

        assertEquals(0, new BigDecimal("0.01").compareTo(ana.getFrete()));
        assertEquals(0, BigDecimal.ZERO.setScale(2).compareTo(bia.getFrete()));
        assertEquals(0, BigDecimal.ZERO.setScale(2).compareTo(carla.getFrete()));

        BigDecimal somaFretes = ana.getFrete().add(bia.getFrete()).add(carla.getFrete());
        assertEquals(0, new BigDecimal("0.01").compareTo(somaFretes));
        assertEquals(0, new BigDecimal("3.01").compareTo(resultado.getTotalLote()));
    }
}

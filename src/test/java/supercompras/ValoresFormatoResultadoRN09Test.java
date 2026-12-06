package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.math.BigDecimal;
import java.util.List;

import org.junit.Test;

public class ValoresFormatoResultadoRN09Test {

    @Test
    public void deveFormatarIdOrdemEscalasESomasDaRN09() {
        MercadoFundo mercado = new MercadoFundo();
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repositorio);

        sistema.receberLista("bia", java.util.Map.of("LEI-0001", 1));
        sistema.receberLista("ana", java.util.Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals(List.of("ana", "bia"), resultado.getPedidos().stream()
                .map(Pedido::getCompradorId)
                .toList());

        for (Pedido pedido : resultado.getPedidos()) {
            assertEquals("PROT-RN09-" + pedido.getCompradorId(), pedido.getId());
            assertEquals(2, pedido.getSubtotal().scale());
            assertEquals(2, pedido.getFrete().scale());
            assertEquals(2, pedido.getTotal().scale());
            assertEquals(2, pedido.getValoresPorSku().get("LEI-0001").scale());
            assertEquals(0, pedido.getSubtotal().add(pedido.getFrete()).compareTo(pedido.getTotal()));
        }

        BigDecimal somaSubtotais = resultado.getPedidos().stream()
                .map(Pedido::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal somaFretes = resultado.getPedidos().stream()
                .map(Pedido::getFrete)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, somaSubtotais.add(somaFretes).compareTo(resultado.getTotalLote()));
        assertEquals(2, resultado.getTotalLote().scale());
    }

    @Test
    public void deveEntregarColecoesImutaveisNaRN09() {
        MercadoFundo mercado = new MercadoFundo();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), new RepositorioEmMemoria());

        sistema.receberLista("bia", java.util.Map.of("LEI-0001", 1));
        sistema.receberLista("ana", java.util.Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();
        Pedido pedido = resultado.getPedidos().get(0);

        assertThrows(UnsupportedOperationException.class,
                () -> resultado.getPedidos().add(pedido));
        assertThrows(UnsupportedOperationException.class,
                () -> pedido.getItens().put("ARR-0002", 1));
        assertThrows(UnsupportedOperationException.class,
                () -> pedido.getValoresPorSku().put("ARR-0002", BigDecimal.ZERO));
    }

    @Test
    public void deveConterIdItensValoresESomaNaRN09() {
        MercadoFundo mercado = new MercadoFundo();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), new RepositorioEmMemoria());

        sistema.receberLista("bia", java.util.Map.of("LEI-0001", 3));
        sistema.receberLista("ana", java.util.Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();
        Pedido ana = resultado.getPedidos().get(0);
        Pedido bia = resultado.getPedidos().get(1);

        assertEquals("PROT-RN09-ana", ana.getId());
        assertEquals("PROT-RN09-bia", bia.getId());
        assertEquals(Integer.valueOf(1), ana.getItens().get("LEI-0001"));
        assertEquals(Integer.valueOf(3), bia.getItens().get("LEI-0001"));

        assertEquals(0, ana.getSubtotal().add(ana.getFrete()).compareTo(ana.getTotal()));
        assertEquals(0, bia.getSubtotal().add(bia.getFrete()).compareTo(bia.getTotal()));

        BigDecimal somaPedidos = ana.getTotal().add(bia.getTotal());
        assertEquals(0, somaPedidos.compareTo(resultado.getTotalLote()));
    }

    @Test
    public void deveNormalizarEscalaDosValoresNoPedidoRN09() {
        Pedido pedido = new Pedido();
        pedido.setSubtotal(new BigDecimal("12.345"));
        pedido.setFrete(new BigDecimal("1"));
        pedido.setTotal(new BigDecimal("13.345"));

        java.util.Map<String, BigDecimal> valores = new java.util.HashMap<>();
        valores.put("LEI-0001", new BigDecimal("12.345"));
        pedido.setValoresPorSku(valores);

        assertEquals(2, pedido.getSubtotal().scale());
        assertEquals(2, pedido.getFrete().scale());
        assertEquals(2, pedido.getTotal().scale());
        assertEquals(2, pedido.getValoresPorSku().get("LEI-0001").scale());

        assertEquals(0, new BigDecimal("12.34").compareTo(pedido.getSubtotal()));
        assertEquals(0, new BigDecimal("1.00").compareTo(pedido.getFrete()));
        assertEquals(0, new BigDecimal("13.34").compareTo(pedido.getTotal()));
        assertEquals(0, new BigDecimal("12.34").compareTo(pedido.getValoresPorSku().get("LEI-0001")));
    }

    private static final class MercadoFundo implements Mercado {
        @Override
        public String nome() {
            return "Mercado RN09";
        }

        @Override
        public java.util.Map<String, BigDecimal> cotarPrecosUnitarios(java.util.Map<String, Integer> itens) {
            return java.util.Map.of("LEI-0001", new BigDecimal("1.005"));
        }

        @Override
        public BigDecimal frete(java.util.Map<String, Integer> itens) {
            return new BigDecimal("0.01");
        }

        @Override
        public String comprar(java.util.Map<String, Integer> itens,
                              java.util.Map<String, BigDecimal> precosUnitarios) {
            return "PROT-RN09";
        }
    }
}

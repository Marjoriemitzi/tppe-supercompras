package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class LoteComprasTest {

    @Test
    public void preservaQuantidadesDaListaDeUmUnicoComprador() {
        MercadoQueRegistraLote mercado = new MercadoQueRegistraLote();
        mercado.comPreco("LEI-0001", "5.00")
                .comPreco("ARR-0001", "6.00");
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2, "ARR-0001", 3));

        sistema.fecharRodada();

        assertEquals(Map.of("LEI-0001", 2, "ARR-0001", 3), mercado.loteRecebido);
    }

    @Test
    public void somaQuantidadesDoMesmoSkuDeCompradoresDiferentes() {
        MercadoQueRegistraLote mercado = new MercadoQueRegistraLote();
        mercado.comPreco("LEI-0001", "5.00");
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), new RepositorioEmMemoria());

        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        sistema.receberLista("bia", Map.of("LEI-0001", 3));
        sistema.fecharRodada();

        assertEquals(Map.of("LEI-0001", 5), mercado.loteRecebido);
    }

    @Test
    public void agrupaSkusDiferentesDeCompradoresDistintos() {
        MercadoQueRegistraLote mercado = new MercadoQueRegistraLote();
        mercado.comPreco("LEI-0001", "5.00")
                .comPreco("ARR-0001", "6.00")
                .comPreco("FEI-0001", "7.00");
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        sistema.receberLista("bia", Map.of("ARR-0001", 3));
        sistema.receberLista("carlos", Map.of("FEI-0001", 4));

        sistema.fecharRodada();

        assertEquals(Map.of("LEI-0001", 2, "ARR-0001", 3, "FEI-0001", 4), mercado.loteRecebido);
    }

    @Test
    public void consolidaQuantidadesDeMultiplosCompradoresComSkusEmComum() {
        MercadoQueRegistraLote mercado = new MercadoQueRegistraLote();
        mercado.comPreco("LEI-0001", "5.00")
                .comPreco("ARR-0001", "6.00")
                .comPreco("FEI-0001", "7.00");
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2, "ARR-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 3, "FEI-0001", 4));
        sistema.receberLista("carlos", Map.of("ARR-0001", 5, "FEI-0001", 2, "LEI-0001", 1));

        sistema.fecharRodada();

        assertEquals(Map.of("LEI-0001", 6, "ARR-0001", 6, "FEI-0001", 6), mercado.loteRecebido);
    }

    @Test
    public void entregaOMesmoLoteConsolidadoATodosOsMercados() {
        MercadoQueRegistraLote mercadoA = new MercadoQueRegistraLote("Mercado A");
        mercadoA.comPreco("LEI-0001", "5.00")
                .comPreco("ARR-0001", "6.00")
                .comPreco("FEI-0001", "7.00")
                .comFrete("2.00")
                .comProtocolo("PROT-A");
        MercadoQueRegistraLote mercadoB = new MercadoQueRegistraLote("Mercado B");
        mercadoB.comPreco("LEI-0001", "6.00")
                .comPreco("ARR-0001", "7.00")
                .comPreco("FEI-0001", "8.00")
                .comFrete("4.00")
                .comProtocolo("PROT-B");
        SistemaCompras sistema = new SistemaCompras(List.of(mercadoA, mercadoB), new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2, "ARR-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 3, "FEI-0001", 4));
        Map<String, Integer> loteEsperado = Map.of("LEI-0001", 5, "ARR-0001", 1, "FEI-0001", 4);

        sistema.fecharRodada();

        assertEquals("Lote recebido pelo Mercado A", loteEsperado, mercadoA.loteRecebido);
        assertEquals("Lote recebido pelo Mercado B", loteEsperado, mercadoB.loteRecebido);
    }

    @Test
    public void impedeInsercaoDeNovoSkuNoLoteConsolidado() {
        Map<String, Integer> lote = LoteCompras.consolidar(
                Map.of("ana", Map.of("LEI-0001", 2)));

        assertThrows(UnsupportedOperationException.class, () -> lote.put("ARR-0001", 3));
        assertEquals(Map.of("LEI-0001", 2), lote);
    }

    @Test
    public void impedeRemocaoDeSkuDoLoteConsolidado() {
        Map<String, Integer> lote = LoteCompras.consolidar(
                Map.of("ana", Map.of("LEI-0001", 2, "ARR-0001", 3)));

        assertThrows(UnsupportedOperationException.class, () -> lote.remove("LEI-0001"));
        assertEquals(Map.of("LEI-0001", 2, "ARR-0001", 3), lote);
    }

    @Test
    public void impedeAlteracaoDeQuantidadeDoLoteConsolidado() {
        Map<String, Integer> lote = LoteCompras.consolidar(
                Map.of("ana", Map.of("LEI-0001", 2)));

        assertThrows(UnsupportedOperationException.class, () -> lote.put("LEI-0001", 999));
        assertEquals(Map.of("LEI-0001", 2), lote);
    }

    private static class MercadoQueRegistraLote extends MercadoFalso {
        private Map<String, Integer> loteRecebido;

        MercadoQueRegistraLote() {
            this("Mercado Teste");
        }

        MercadoQueRegistraLote(String nome) {
            super(nome);
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
                throws MercadoIndisponivelException {
            loteRecebido = new HashMap<>(itens);
            return super.cotarPrecosUnitarios(itens);
        }
    }
}

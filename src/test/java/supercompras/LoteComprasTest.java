package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class LoteComprasTest {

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

    private static class MercadoQueRegistraLote extends MercadoFalso {
        private Map<String, Integer> loteRecebido;

        MercadoQueRegistraLote() {
            super("Mercado Teste");
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
                throws MercadoIndisponivelException {
            loteRecebido = new HashMap<>(itens);
            return super.cotarPrecosUnitarios(itens);
        }
    }
}

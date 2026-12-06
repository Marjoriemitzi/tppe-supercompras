package supercompras;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * RN-06: empate no total ja arredondado escolhe o menor nome.
 * A ordem em que os mercados foram informados nao importa.
 */
public class SistemaComprasRn06Test {

    @Test
    public void desempataPeloMenorNomeQuandoOsTotaisArredondadosSaoIguais() {
        MercadoFalso zeta = new MercadoFalso("zeta")
                .comPreco("LEI-0001", "0.115")
                .comFrete("0.00")
                .comProtocolo("PROT-ZETA");
        MercadoFalso alfa = new MercadoFalso("alfa")
                .comPreco("LEI-0001", "0.125")
                .comFrete("0.00")
                .comProtocolo("PROT-ALFA");

        SistemaCompras sistema = new SistemaCompras(
                List.of(zeta, alfa),
                new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("alfa", resultado.getMercadoVencedor());
        assertEquals("PROT-ALFA", resultado.getProtocolo());
    }
}
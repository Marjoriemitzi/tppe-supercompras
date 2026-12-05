package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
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

    @Test
    public void deveLancarIllegalStateExceptionAoFecharRodadaSemListasPendentes() {
        MercadoFalso mercado = new MercadoFalso("Mercado Bairro")
                .comPreco("LEI-0001", "4.00")
                .comFrete("2.00")
                .comProtocolo("PROT-11");
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        assertThrows(IllegalStateException.class, sistema::fecharRodada);
        assertEquals(0, mercado.getChamadasComprar());
        assertTrue(repo.todosSalvos().isEmpty());
    }

    @Test
    public void deveLancarIllegalStateExceptionAoFecharSegundaRodadaSemNovasListas() {
        MercadoFalso mercado = new MercadoFalso("Mercado Bairro")
                .comPreco("LEI-0001", "4.00")
                .comFrete("2.00")
                .comProtocolo("PROT-12");
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        sistema.fecharRodada();

        assertThrows(IllegalStateException.class, sistema::fecharRodada);
        assertEquals(1, mercado.getChamadasComprar());
        assertEquals(1, repo.todosSalvos().size());
    }

    @Test
    public void devePreservarListasQuandoNenhumMercadoApresentaCotacaoValida() {
        MercadoFalso indisponivel = new MercadoFalso("Mercado Fora")
                .falhandoNaCotacao(new MercadoIndisponivelException("timeout"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(indisponivel), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        sistema.receberLista("bia", Map.of("ARR-0001", 1));

        assertThrows(SemCotacaoValidaException.class, sistema::fecharRodada);
        assertEquals(2, sistema.listas.size());
        assertTrue(repo.todosSalvos().isEmpty());
    }

    @Test
    public void devePreservarListasQuandoNaoHaMercadosCadastrados() {
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        assertThrows(SemCotacaoValidaException.class, sistema::fecharRodada);
        assertEquals(1, sistema.listas.size());
        assertTrue(repo.todosSalvos().isEmpty());
    }

    @Test
    public void devePreservarListasQuandoCompraFalhaEpermitirNovaTentativa() {
        MercadoFalso mercado = new MercadoFalso("Mercado Instavel")
                .comPreco("LEI-0001", "4.00")
                .comFrete("2.00")
                .falhandoNaCompra(new MercadoIndisponivelException("servico indisponivel"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        assertThrows(CompraNaoRealizadaException.class, sistema::fecharRodada);
        assertEquals(1, sistema.listas.size());
        assertTrue(repo.todosSalvos().isEmpty());

        mercado.falhandoNaCompra(null).comProtocolo("PROT-RECUPERADO");
        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("PROT-RECUPERADO", resultado.getProtocolo());
        assertTrue(sistema.listas.isEmpty());
        assertEquals(1, repo.todosSalvos().size());
    }

    @Test
    public void devePreservarListasQuandoMercadoRetornaProtocoloEmBrancoOuNulo() {
        MercadoFalso mercado = new MercadoFalso("Mercado Sem Protocolo")
                .comPreco("LEI-0001", "4.00")
                .comFrete("2.00")
                .comProtocolo("   ");
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        assertThrows(CompraNaoRealizadaException.class, sistema::fecharRodada);
        assertEquals(1, sistema.listas.size());
        assertTrue(repo.todosSalvos().isEmpty());
    }

    @Test
    public void devePropagarErrorNaCompraPreservandoListas() {
        MercadoFalso mercado = new MercadoFalso("Mercado Critico")
                .comPreco("LEI-0001", "4.00")
                .comFrete("2.00")
                .falhandoNaCompra(new AssertionError("falha grave na JVM"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        assertThrows(AssertionError.class, sistema::fecharRodada);
        assertEquals(1, sistema.listas.size());
        assertTrue(repo.todosSalvos().isEmpty());
    }

    @Test
    public void deveContinuarSalvandoDemaisPedidosELancarPersistenciaExceptionComContexto() {
        MercadoFalso mercado = new MercadoFalso("Mercado Popular")
                .comPreco("LEI-0001", "5.00")
                .comFrete("3.00")
                .comProtocolo("PROT-900");
        RuntimeException falhaBia = new PersistenciaException("erro disco bia", new RuntimeException("io"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria()
                .falharAoSalvar("bia", falhaBia);
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 2));
        sistema.receberLista("carlos", Map.of("LEI-0001", 3));

        PersistenciaException ex = assertThrows(PersistenciaException.class, sistema::fecharRodada);

        assertEquals(2, repo.todosSalvos().size());
        assertEquals(1, repo.buscarPorComprador("ana").size());
        assertEquals(0, repo.buscarPorComprador("bia").size());
        assertEquals(1, repo.buscarPorComprador("carlos").size());
        assertTrue(sistema.listas.isEmpty());
        assertTrue(ex.getMessage().contains("PROT-900"));
        assertTrue(ex.getMessage().contains("Mercado Popular"));
        assertSame(falhaBia, ex.getCause());
    }
}

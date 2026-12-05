package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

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

    @Test
    public void deveAcumularMultiplasFalhasComAddSuppressedNaOrdemDeOcorrencia() {
        MercadoFalso mercado = new MercadoFalso("Mercado Central")
                .comPreco("LEI-0001", "5.00")
                .comFrete("4.00")
                .comProtocolo("PROT-901");
        RuntimeException falhaAna = new PersistenciaException("falha ana", new RuntimeException("1"));
        RuntimeException falhaCarlos = new IllegalStateException("falha carlos");
        RuntimeException falhaDuda = new PersistenciaException("falha duda", new RuntimeException("3"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria()
                .falharAoSalvar("ana", falhaAna)
                .falharAoSalvar("carlos", falhaCarlos)
                .falharAoSalvar("duda", falhaDuda);
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 1));
        sistema.receberLista("carlos", Map.of("LEI-0001", 1));
        sistema.receberLista("duda", Map.of("LEI-0001", 1));

        PersistenciaException ex = assertThrows(PersistenciaException.class, sistema::fecharRodada);

        assertEquals(1, repo.todosSalvos().size());
        assertEquals(1, repo.buscarPorComprador("bia").size());
        assertTrue(sistema.listas.isEmpty());
        assertTrue(ex.getMessage().contains("PROT-901"));
        assertTrue(ex.getMessage().contains("Mercado Central"));
        assertSame(falhaAna, ex.getCause());
        assertEquals(2, ex.getSuppressed().length);
        assertSame(falhaCarlos, ex.getSuppressed()[0]);
        assertSame(falhaDuda, ex.getSuppressed()[1]);
    }

    @Test
    public void devePropagarErrorNaPersistenciaSemEngolirMantendoListasConsumidas() {
        MercadoFalso mercado = new MercadoFalso("Mercado Central")
                .comPreco("LEI-0001", "5.00")
                .comFrete("0.00")
                .comProtocolo("PROT-ERR");
        PedidoRepositorio repoComError = new PedidoRepositorio() {
            @Override
            public void salvar(Pedido pedido) {
                throw new AssertionError("erro fatal na persistencia");
            }

            @Override
            public List<Pedido> buscarPorComprador(String compradorId) {
                return List.of();
            }
        };
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repoComError);
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        assertThrows(AssertionError.class, sistema::fecharRodada);
        assertTrue(sistema.listas.isEmpty());
    }

    @Test
    public void deveRegistrarLogWarningSanitizadoEmLinhaUnicaAoFalharPersistencia() {
        Logger root = Logger.getLogger("");
        List<LogRecord> registros = new ArrayList<>();
        Handler coletor = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record != null) {
                    registros.add(record);
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        root.addHandler(coletor);
        try {
            MercadoFalso mercado = new MercadoFalso("Mercado\nFAKE\rINFO")
                    .comPreco("LEI-0001", "5.00")
                    .comFrete("0.00")
                    .comProtocolo("PROT\nINJ");
            RepositorioEmMemoria repo = new RepositorioEmMemoria()
                    .falharAoSalvar("ana", new PersistenciaException("erro\nforjado", new RuntimeException()));
            SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);
            sistema.receberLista("ana", Map.of("LEI-0001", 1));

            assertThrows(PersistenciaException.class, sistema::fecharRodada);

            List<LogRecord> avisos = registros.stream()
                    .filter(r -> r.getLevel().intValue() >= Level.WARNING.intValue())
                    .toList();
            assertFalse("Esperava pelo menos um log de nivel WARNING ou superior", avisos.isEmpty());
            for (LogRecord aviso : avisos) {
                String msg = aviso.getMessage();
                assertFalse("Log nao pode conter quebra de linha \\n", msg.contains("\n"));
                assertFalse("Log nao pode conter retorno de carro \\r", msg.contains("\r"));
            }
        } finally {
            root.removeHandler(coletor);
        }
    }

    @Test
    public void deveRejeitarDependenciasNulasNoConstrutorDeSistemaCompras() {
        RepositorioEmMemoria repo = new RepositorioEmMemoria();

        assertThrows(IllegalArgumentException.class, () -> new SistemaCompras(null, repo));
        assertThrows(IllegalArgumentException.class, () -> new SistemaCompras(List.of(), null));
    }

    @Test
    public void deveProtegerListaDeMercadosContraMutacaoExternaAposConstrucao() {
        MercadoFalso mercado = new MercadoFalso("Mercado Fiel")
                .comPreco("LEI-0001", "3.00")
                .comFrete("1.00")
                .comProtocolo("PROT-DEF");
        List<Mercado> mercadosMutaveis = new ArrayList<>();
        mercadosMutaveis.add(mercado);
        RepositorioEmMemoria repo = new RepositorioEmMemoria();

        SistemaCompras sistema = new SistemaCompras(mercadosMutaveis, repo);
        mercadosMutaveis.clear();

        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("Mercado Fiel", resultado.getMercadoVencedor());
        assertEquals("PROT-DEF", resultado.getProtocolo());
    }

    @Test
    public void devePreservarListasQuandoCompraLancaRuntimeExceptionOuProtocoloNulo() {
        MercadoFalso mercadoRuntime = new MercadoFalso("Mercado Runtime")
                .comPreco("LEI-0001", "4.00")
                .comFrete("1.00")
                .falhandoNaCompra(new IllegalStateException("falha inesperada"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercadoRuntime), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        assertThrows(CompraNaoRealizadaException.class, sistema::fecharRodada);
        assertEquals(1, sistema.listas.size());

        mercadoRuntime.falhandoNaCompra(null).comProtocolo(null);
        assertThrows(CompraNaoRealizadaException.class, sistema::fecharRodada);
        assertEquals(1, sistema.listas.size());
        assertTrue(repo.todosSalvos().isEmpty());
    }

    @Test
    public void devePreservarListasENaoComprarQuandoFreteFalhaOuRetornaNulo() {
        MercadoFalso mercadoSemFrete = new MercadoFalso("Mercado Sem Frete")
                .comPreco("LEI-0001", "4.00")
                .falhandoNoFrete(new MercadoIndisponivelException("frete fora do ar"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercadoSemFrete), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        assertThrows(SemCotacaoValidaException.class, sistema::fecharRodada);
        assertEquals(0, mercadoSemFrete.getChamadasComprar());
        assertEquals(1, sistema.listas.size());

        mercadoSemFrete.falhandoNoFrete(null).comFrete(null);
        assertThrows(SemCotacaoValidaException.class, sistema::fecharRodada);
        assertEquals(0, mercadoSemFrete.getChamadasComprar());
        assertEquals(1, sistema.listas.size());
    }

    @Test
    public void devePropagarErrorNaCotacaoSemEngolirPreservandoListas() {
        MercadoFalso mercadoFatal = new MercadoFalso("Mercado Fatal")
                .falhandoNaCotacao(new AssertionError("erro grave na cotacao"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercadoFatal), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        assertThrows(AssertionError.class, sistema::fecharRodada);
        assertEquals(1, sistema.listas.size());
        assertEquals(0, mercadoFatal.getChamadasComprar());
    }

    @Test
    public void deveTentarSalvarTodosMesmoQuandoTodosOsPedidosFalham() {
        MercadoFalso mercado = new MercadoFalso("Mercado Total Falha")
                .comPreco("LEI-0001", "3.00")
                .comFrete("0.00")
                .comProtocolo("PROT-ALL-FAIL");
        RuntimeException erro1 = new PersistenciaException("erro 1", new RuntimeException());
        RuntimeException erro2 = new PersistenciaException("erro 2", new RuntimeException());
        RuntimeException erro3 = new PersistenciaException("erro 3", new RuntimeException());
        RepositorioEmMemoria repo = new RepositorioEmMemoria()
                .falharAoSalvar("ana", erro1)
                .falharAoSalvar("bia", erro2)
                .falharAoSalvar("carlos", erro3);
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 2));
        sistema.receberLista("carlos", Map.of("LEI-0001", 3));

        PersistenciaException ex = assertThrows(PersistenciaException.class, sistema::fecharRodada);

        assertTrue(repo.todosSalvos().isEmpty());
        assertTrue(sistema.listas.isEmpty());
        assertTrue(ex.getMessage().contains("PROT-ALL-FAIL"));
        assertTrue(ex.getMessage().contains("Mercado Total Falha"));
        assertSame(erro1, ex.getCause());
        assertEquals(2, ex.getSuppressed().length);
        assertSame(erro2, ex.getSuppressed()[0]);
        assertSame(erro3, ex.getSuppressed()[1]);
    }

    @Test
    public void deveEntregarPedidosAoRepositorioEmOrdemCrescenteDeComprador() {
        MercadoFalso mercado = new MercadoFalso("Mercado Ordem")
                .comPreco("LEI-0001", "5.00")
                .comFrete("3.00")
                .comProtocolo("PROT-ORD");
        RepositorioEmMemoria repo = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("carlos", Map.of("LEI-0001", 3));
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 2));

        ResultadoRodada resultado = sistema.fecharRodada();

        List<String> ordemResultado = resultado.getPedidos().stream().map(Pedido::getCompradorId).toList();
        List<String> ordemPersistencia = repo.todosSalvos().stream().map(Pedido::getCompradorId).toList();
        assertEquals(List.of("ana", "bia", "carlos"), ordemResultado);
        assertEquals(List.of("ana", "bia", "carlos"), ordemPersistencia);
    }

    @Test
    public void deveDefinirCausaESuppressedSeguindoOrdemCrescenteDeComprador() {
        MercadoFalso mercado = new MercadoFalso("Mercado Ordem Falha")
                .comPreco("LEI-0001", "5.00")
                .comFrete("0.00")
                .comProtocolo("PROT-ORD-ERR");
        RuntimeException falhaAna = new PersistenciaException("falha ana", new RuntimeException("1"));
        RuntimeException falhaCarlos = new PersistenciaException("falha carlos", new RuntimeException("2"));
        RepositorioEmMemoria repo = new RepositorioEmMemoria()
                .falharAoSalvar("ana", falhaAna)
                .falharAoSalvar("carlos", falhaCarlos);
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

        sistema.receberLista("carlos", Map.of("LEI-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 1));
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        PersistenciaException ex = assertThrows(PersistenciaException.class, sistema::fecharRodada);

        assertEquals(1, repo.todosSalvos().size());
        assertEquals("bia", repo.todosSalvos().get(0).getCompradorId());
        assertSame(falhaAna, ex.getCause());
        assertEquals(1, ex.getSuppressed().length);
        assertSame(falhaCarlos, ex.getSuppressed()[0]);
    }
}

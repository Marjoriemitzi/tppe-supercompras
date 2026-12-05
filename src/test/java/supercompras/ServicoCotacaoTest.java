package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.junit.Test;

public class ServicoCotacaoTest {

    @Test
    public void continuaComMercadoSaudavelQuandoMercadoMaisBaratoFalhaNaCotacao() {
        MercadoQueRegistraOperacoes mercadoA =
                new MercadoQueRegistraOperacoes("Mercado A", "2.00", "PROT-A", true);
        MercadoQueRegistraOperacoes mercadoB =
                new MercadoQueRegistraOperacoes("Mercado B", "5.00", "PROT-B", false);
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercadoA, mercadoB), repositorio);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("Consultas ao Mercado A", 1, mercadoA.chamadasCotacao);
        assertTrue("Mercado A lançou indisponibilidade ao cotar", mercadoA.indisponibilidadeProduzida);
        assertEquals("Compras tentadas no Mercado A", 0, mercadoA.chamadasCompra);
        assertEquals("Consultas ao Mercado B", 1, mercadoB.chamadasCotacao);
        assertEquals("Compras tentadas no Mercado B", 1, mercadoB.chamadasCompra);
        assertEquals("Mercado B", resultado.getMercadoVencedor());
        assertEquals("PROT-B", resultado.getProtocolo());
        verificaPedidoDaCompra(resultado, repositorio);
    }

    @Test
    public void selecionaMercadoMaisBaratoQuandoAmbosEstaoDisponiveis() {
        MercadoQueRegistraOperacoes mercadoA =
                new MercadoQueRegistraOperacoes("Mercado A", "2.00", "PROT-A", false);
        MercadoQueRegistraOperacoes mercadoB =
                new MercadoQueRegistraOperacoes("Mercado B", "5.00", "PROT-B", false);
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercadoA, mercadoB), repositorio);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("Consultas ao Mercado A", 1, mercadoA.chamadasCotacao);
        assertEquals("Consultas ao Mercado B", 1, mercadoB.chamadasCotacao);
        assertFalse("Indisponibilidade no Mercado A", mercadoA.indisponibilidadeProduzida);
        assertFalse("Indisponibilidade no Mercado B", mercadoB.indisponibilidadeProduzida);
        assertEquals("Compras tentadas no Mercado A", 1, mercadoA.chamadasCompra);
        assertEquals("Compras tentadas no Mercado B", 0, mercadoB.chamadasCompra);
        assertEquals("Mercado A", resultado.getMercadoVencedor());
        assertEquals("PROT-A", resultado.getProtocolo());
        verificaPedidoDaCompra(resultado, repositorio);
    }

    @Test
    public void propagaAssertionErrorLancadoDuranteCotacao() {
        AssertionError erroEsperado = new AssertionError("Erro simulado durante a cotacao");
        MercadoQueRegistraOperacoes mercadoA =
                new MercadoQueRegistraOperacoes("Mercado A", "2.00", "PROT-A", erroEsperado);
        MercadoQueRegistraOperacoes mercadoB =
                new MercadoQueRegistraOperacoes("Mercado B", "5.00", "PROT-B", false);
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercadoA, mercadoB), repositorio);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        AssertionError erroRecebido = assertThrows(AssertionError.class, sistema::fecharRodada);

        assertSame(erroEsperado, erroRecebido);
        verificaRodadaInterrompida(sistema, repositorio, mercadoA, mercadoB);
    }

    @Test
    public void propagaOutOfMemoryErrorSimuladoDuranteCotacao() {
        OutOfMemoryError erroEsperado = new OutOfMemoryError("Erro simulado durante a cotacao");
        MercadoQueRegistraOperacoes mercadoA =
                new MercadoQueRegistraOperacoes("Mercado A", "2.00", "PROT-A", erroEsperado);
        MercadoQueRegistraOperacoes mercadoB =
                new MercadoQueRegistraOperacoes("Mercado B", "5.00", "PROT-B", false);
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(mercadoA, mercadoB), repositorio);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        OutOfMemoryError erroRecebido = assertThrows(OutOfMemoryError.class, sistema::fecharRodada);

        assertSame(erroEsperado, erroRecebido);
        verificaRodadaInterrompida(sistema, repositorio, mercadoA, mercadoB);
    }

    @Test
    public void desqualificaMercadoComNomeNulo() {
        verificaDesqualificacao(new MercadoComCotacaoConfiguravel(null, precoDoLote("2.00"), "PROT-A"));
    }

    @Test
    public void desqualificaMercadoComNomeVazio() {
        verificaDesqualificacao(new MercadoComCotacaoConfiguravel("", precoDoLote("2.00"), "PROT-A"));
    }

    @Test
    public void desqualificaMercadoComNomeEmBranco() {
        verificaDesqualificacao(new MercadoComCotacaoConfiguravel(" \t ", precoDoLote("2.00"), "PROT-A"));
    }

    @Test
    public void desqualificaMercadoQueNaoCotouSkuObrigatorio() {
        verificaDesqualificacao(new MercadoComCotacaoConfiguravel("Mercado A", Map.of(), "PROT-A"));
    }

    @Test
    public void desqualificaMercadoComPrecoObrigatorioNulo() {
        Map<String, BigDecimal> precos = new HashMap<>();
        precos.put("LEI-0001", null);

        verificaDesqualificacao(new MercadoComCotacaoConfiguravel("Mercado A", precos, "PROT-A"));
    }

    @Test
    public void desqualificaMercadoQueRetornaMapaDePrecosNulo() {
        MercadoComCotacaoConfiguravel mercadoA = new MercadoComCotacaoConfiguravel("Mercado A", null, "PROT-A");

        verificaDesqualificacao(mercadoA);

        assertTrue("O Mercado A foi consultado", mercadoA.chamadasCotacao > 0);
    }

    @Test
    public void desqualificaMercadoComPrecoNegativo() {
        verificaDesqualificacao(mercadoAComPreco("-1.00"));
    }

    @Test
    public void desqualificaMercadoComPrecoZero() {
        verificaDesqualificacao(mercadoAComPreco("0.00"));
    }

    @Test
    public void desqualificaMercadoComPrecoPositivoAbaixoDoMinimo() {
        verificaDesqualificacao(mercadoAComPreco("0.009"));
    }

    @Test
    public void aceitaMercadoComPrecoUnitarioIgualAoMinimo() {
        verificaCompraDoMercadoA(mercadoAComPreco("0.01"));
    }

    @Test
    public void ignoraSkuAdicionalNaoSolicitadoNaCotacao() {
        Map<String, BigDecimal> precos = Map.of(
                "LEI-0001", new BigDecimal("2.00"), "ARR-0001", new BigDecimal("100.00"));

        verificaCompraDoMercadoA(new MercadoComCotacaoConfiguravel("Mercado A", precos, "PROT-A"));
    }

    @Test
    public void aceitaPrecoUnitarioValidoComMaisDeDuasCasasDecimais() {
        verificaCompraDoMercadoA(mercadoAComPreco("1.2345"));
    }

    @Test
    public void continuaComMercadoSaudavelQuandoOutroLancaRuntimeExceptionNaCotacao() {
        RuntimeException falha = new IllegalStateException("Falha operacional simulada");
        MercadoComCotacaoConfiguravel mercadoA =
                new MercadoComCotacaoConfiguravel("Mercado A", precoDoLote("2.00"), "PROT-A", falha);

        verificaDesqualificacao(mercadoA);

        assertTrue("O Mercado A foi consultado", mercadoA.chamadasCotacao > 0);
        assertSame(falha, mercadoA.falhaLancada);
    }

    @Test
    public void continuaComMercadoSaudavelQuandoMapaDePrecosFalhaDuranteLeitura() {
        MapaDePrecosComFalhaDeLeitura precos = new MapaDePrecosComFalhaDeLeitura();
        MercadoComCotacaoConfiguravel mercadoA = new MercadoComCotacaoConfiguravel("Mercado A", precos, "PROT-A");

        verificaDesqualificacao(mercadoA);

        assertTrue("O Mercado A foi consultado", mercadoA.chamadasCotacao > 0);
        assertTrue("O mapa externo lançou a falha de leitura", precos.falhaProduzida);
    }

    @Test
    public void aceitaMercadoComFreteZero() {
        RodadaComFrete rodada = new RodadaComFrete(BigDecimal.ZERO);

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        verificaOrdem(rodada.operacoes, "A:precos", "A:frete");
        assertEquals(BigDecimal.ZERO, rodada.mercadoA.freteRetornado);
        verificaCompraComFrete(rodada, resultado, rodada.mercadoA, rodada.mercadoB);
    }

    @Test
    public void desqualificaMercadoComFreteNegativo() {
        verificaRejeicaoDeFrete(new BigDecimal("-1.00"));
    }

    @Test
    public void desqualificaMercadoComFreteNulo() {
        verificaRejeicaoDeFrete(null);
    }

    @Test
    public void consultaPrecosEFreteAntesDaCompra() {
        RodadaComFrete rodada = new RodadaComFrete(BigDecimal.ZERO);

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        verificaOrdem(rodada.operacoes, "A:precos", "A:frete");
        verificaOrdem(rodada.operacoes, "A:frete", "A:compra");
        verificaOrdem(rodada.operacoes, "B:precos", "B:frete");
        verificaOrdem(rodada.operacoes, "B:frete", "A:compra");
        verificaCompraComFrete(rodada, resultado, rodada.mercadoA, rodada.mercadoB);
    }

    @Test
    public void continuaComMercadoSaudavelQuandoOutroFalhaNoFrete() {
        MercadoIndisponivelException falha = new MercadoIndisponivelException("Falha simulada durante o frete");
        verificaContinuidadeAposFalhaNoFrete(falha, () -> { throw falha; });
    }

    @Test
    public void continuaComMercadoSaudavelQuandoOutroLancaRuntimeExceptionNoFrete() {
        IllegalStateException falha = new IllegalStateException("Falha operacional simulada durante o frete");
        verificaContinuidadeAposFalhaNoFrete(falha, () -> { throw falha; });
    }

    @Test
    public void propagaAssertionErrorLancadoDuranteFreteSemRealizarCompra() {
        verificaPropagacaoNoFrete(AssertionError.class, new AssertionError("Erro simulado durante o frete"));
    }

    @Test
    public void propagaOutOfMemoryErrorSimuladoDuranteFreteSemRealizarCompra() {
        verificaPropagacaoNoFrete(OutOfMemoryError.class, new OutOfMemoryError("Erro simulado durante o frete"));
    }

    @Test
    public void preservaPrecosCotadosQuandoOutroMercadoAlteraMapaOriginal() {
        Map<String, BigDecimal> precos = new HashMap<>(precoDoLote("2.00"));
        BigDecimal precoAlterado = new BigDecimal("999.00");
        RodadaComFrete rodada = new RodadaComFrete(precos, BigDecimal.ZERO);
        Runnable alterarPrecos = () -> {
            precos.put("LEI-0001", precoAlterado);
            rodada.operacoes.add("A:mutacao");
        };
        rodada.mercadoB.aoCotar = () -> {
            if (rodada.operacoes.contains("A:precos")) {
                alterarPrecos.run();
            } else {
                // Se B cotar primeiro, a mutação ainda precisa ocorrer após A devolver os preços.
                rodada.mercadoA.consultaFrete = () -> {
                    alterarPrecos.run();
                    return BigDecimal.ZERO;
                };
            }
        };

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        assertTrue("B foi consultado", rodada.operacoes.contains("B:precos"));
        assertEquals("O mapa de origem foi alterado", precoAlterado, precos.get("LEI-0001"));
        verificaOrdem(rodada.operacoes, "A:precos", "A:mutacao");
        verificaOrdem(rodada.operacoes, "A:mutacao", "A:compra");
        verificaCompraComFrete(rodada, resultado, rodada.mercadoA, rodada.mercadoB);
        verificaPrecoOriginalNaCompra(rodada.mercadoA);
    }

    @Test
    public void capturaPrecosAntesQueMercadoOsAltereDuranteFrete() {
        verificaCapturaAntesDaMutacaoNoFrete(
                precos -> precos.put("LEI-0001", new BigDecimal("999.00")), precoDoLote("999.00"));
    }

    @Test
    public void preservaSkusObrigatoriosQuandoMercadoLimpaMapaDuranteFrete() {
        verificaCapturaAntesDaMutacaoNoFrete(Map::clear, Map.of());
    }

    @Test
    public void ignoraSkuAdicionalComPrecoNulo() {
        verificaElegibilidadeComExtra(null);
    }

    @Test
    public void ignoraSkuAdicionalComPrecoInferiorAoMinimo() {
        verificaElegibilidadeComExtra(new BigDecimal("-1.00"));
    }

    private static void verificaRejeicaoDeFrete(BigDecimal freteInvalido) {
        RodadaComFrete rodada = new RodadaComFrete(freteInvalido);

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        verificaOrdem(rodada.operacoes, "A:precos", "A:frete");
        assertEquals(freteInvalido, rodada.mercadoA.freteRetornado);
        verificaCompraComFrete(rodada, resultado, rodada.mercadoB, rodada.mercadoA);
    }

    private static void verificaContinuidadeAposFalhaNoFrete(Exception falha, ConsultaFrete consultaFrete) {
        RodadaComFrete rodada = new RodadaComFrete(BigDecimal.ZERO);
        rodada.mercadoA.consultaFrete = consultaFrete;

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        verificaOrdem(rodada.operacoes, "A:precos", "A:frete");
        assertSame(falha, rodada.mercadoA.falhaLancadaNoFrete);
        verificaCompraComFrete(rodada, resultado, rodada.mercadoB, rodada.mercadoA);
    }

    private static <T extends Error> void verificaPropagacaoNoFrete(Class<T> tipo, T erro) {
        RodadaComFrete rodada = new RodadaComFrete(BigDecimal.ZERO);
        rodada.mercadoA.consultaFrete = () -> { throw erro; };

        T recebido = assertThrows(tipo, rodada.sistema::fecharRodada);

        assertSame(erro, recebido);
        assertSame(erro, rodada.mercadoA.falhaLancadaNoFrete);
        verificaOrdem(rodada.operacoes, "A:precos", "A:frete");
        assertEquals("Compras em A. Operações: " + rodada.operacoes, 0, rodada.mercadoA.chamadasCompra);
        assertEquals("Compras em B. Operações: " + rodada.operacoes, 0, rodada.mercadoB.chamadasCompra);
        assertTrue("Nenhum pedido foi registrado", rodada.repositorio.todosSalvos().isEmpty());
        assertEquals("Listas pendentes", Map.of("ana", Map.of("LEI-0001", 2)), rodada.sistema.listas);
    }

    private static void verificaCapturaAntesDaMutacaoNoFrete(Consumer<Map<String, BigDecimal>> mutacao,
                                                            Map<String, BigDecimal> precosAposFrete) {
        Map<String, BigDecimal> precos = new HashMap<>(precoDoLote("2.00"));
        RodadaComFrete rodada = new RodadaComFrete(precos, BigDecimal.ZERO);
        rodada.mercadoA.consultaFrete = () -> {
            mutacao.accept(precos);
            return BigDecimal.ZERO;
        };

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        assertEquals("Mapa original após o frete", precosAposFrete, precos);
        verificaOrdem(rodada.operacoes, "A:precos", "A:frete");
        verificaOrdem(rodada.operacoes, "A:frete", "A:compra");
        verificaCompraComFrete(rodada, resultado, rodada.mercadoA, rodada.mercadoB);
        verificaPrecoOriginalNaCompra(rodada.mercadoA);
    }

    private static void verificaElegibilidadeComExtra(BigDecimal precoExtra) {
        Map<String, BigDecimal> precos = new HashMap<>(precoDoLote("2.00"));
        precos.put("ARR-0001", precoExtra);
        RodadaComFrete rodada = new RodadaComFrete(precos, BigDecimal.ZERO);

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        assertTrue("O mapa retornado contém o SKU extra", rodada.mercadoA.precos.containsKey("ARR-0001"));
        assertEquals(precoExtra, rodada.mercadoA.precos.get("ARR-0001"));
        verificaCompraComFrete(rodada, resultado, rodada.mercadoA, rodada.mercadoB);
    }

    private static void verificaPrecoOriginalNaCompra(MercadoComFreteConfiguravel mercado) {
        BigDecimal precoRecebido = mercado.precosRecebidosNaCompra.get("LEI-0001");
        assertNotNull("O SKU obrigatório foi recebido na compra", precoRecebido);
        assertEquals("Preço original na compra, recebido " + precoRecebido,
                0, new BigDecimal("2.00").compareTo(precoRecebido));
    }

    private static void verificaOrdem(List<String> operacoes, String anterior, String posterior) {
        int primeiro = operacoes.indexOf(anterior);
        int segundo = operacoes.indexOf(posterior);
        assertTrue(anterior + " deve ocorrer antes de " + posterior + ". Operações: " + operacoes,
                primeiro >= 0 && segundo > primeiro);
    }

    private static void verificaCompraComFrete(RodadaComFrete rodada, ResultadoRodada resultado,
                                               MercadoComFreteConfiguravel vencedor,
                                               MercadoComFreteConfiguravel outroMercado) {
        assertEquals("Compras no outro mercado. Operações: " + rodada.operacoes, 0, outroMercado.chamadasCompra);
        assertTrue("O mercado esperado cotou preços", rodada.operacoes.contains(vencedor.id + ":precos"));
        assertEquals("Compras no vencedor", 1, vencedor.chamadasCompra);
        assertEquals(vencedor.nome(), resultado.getMercadoVencedor());
        assertEquals(vencedor.protocolo, resultado.getProtocolo());
        verificaPedidoDaCompra(resultado, rodada.repositorio);
    }

    private interface ConsultaFrete {
        BigDecimal consultar() throws MercadoIndisponivelException;
    }

    private static final class RodadaComFrete {
        private final List<String> operacoes = new ArrayList<>();
        private final MercadoComFreteConfiguravel mercadoA;
        private final MercadoComFreteConfiguravel mercadoB =
                new MercadoComFreteConfiguravel("B", precoDoLote("5.00"), BigDecimal.ZERO, operacoes);
        private final RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        private final SistemaCompras sistema;

        private RodadaComFrete(BigDecimal freteA) {
            this(precoDoLote("2.00"), freteA);
        }

        private RodadaComFrete(Map<String, BigDecimal> precosA, BigDecimal freteA) {
            mercadoA = new MercadoComFreteConfiguravel("A", precosA, freteA, operacoes);
            sistema = new SistemaCompras(List.of(mercadoA, mercadoB), repositorio);
            sistema.receberLista("ana", Map.of("LEI-0001", 2));
        }
    }

    private static final class MercadoComFreteConfiguravel implements Mercado {
        private final String id;
        private final String protocolo;
        private final Map<String, BigDecimal> precos;
        private final List<String> operacoes;
        private ConsultaFrete consultaFrete;
        private Runnable aoCotar = () -> {};
        private BigDecimal freteRetornado;
        private Throwable falhaLancadaNoFrete;
        private int chamadasCompra;
        private Map<String, BigDecimal> precosRecebidosNaCompra;

        private MercadoComFreteConfiguravel(String id, Map<String, BigDecimal> precos, BigDecimal frete,
                                             List<String> operacoes) {
            this.id = id;
            this.protocolo = "PROT-" + id;
            this.precos = precos;
            this.operacoes = operacoes;
            this.consultaFrete = () -> frete;
        }

        @Override
        public String nome() {
            return "Mercado " + id;
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> lote) {
            aoCotar.run();
            operacoes.add(id + ":precos");
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> lote) throws MercadoIndisponivelException {
            operacoes.add(id + ":frete");
            try {
                freteRetornado = consultaFrete.consultar();
                return freteRetornado;
            } catch (MercadoIndisponivelException | RuntimeException | Error falha) {
                falhaLancadaNoFrete = falha;
                throw falha;
            }
        }

        @Override
        public String comprar(Map<String, Integer> lote, Map<String, BigDecimal> precosUnitarios) {
            chamadasCompra++;
            operacoes.add(id + ":compra");
            precosRecebidosNaCompra = new HashMap<>(precosUnitarios);
            return protocolo;
        }
    }

    private static Map<String, BigDecimal> precoDoLote(String precoUnitario) {
        return Map.of("LEI-0001", new BigDecimal(precoUnitario));
    }

    private static MercadoComCotacaoConfiguravel mercadoAComPreco(String precoUnitario) {
        return new MercadoComCotacaoConfiguravel("Mercado A", precoDoLote(precoUnitario), "PROT-A");
    }

    private static MercadoComCotacaoConfiguravel mercadoSaudavelB() {
        return new MercadoComCotacaoConfiguravel("Mercado B", precoDoLote("5.00"), "PROT-B");
    }

    private static void verificaDesqualificacao(MercadoComCotacaoConfiguravel mercadoA) {
        MercadoComCotacaoConfiguravel mercadoB = mercadoSaudavelB();
        verificaCompra(List.of(mercadoA, mercadoB), mercadoB, mercadoA);
    }

    private static void verificaCompraDoMercadoA(MercadoComCotacaoConfiguravel mercadoA) {
        MercadoComCotacaoConfiguravel mercadoB = mercadoSaudavelB();
        verificaCompra(List.of(mercadoA, mercadoB), mercadoA, mercadoB);
    }

    private static void verificaCompra(List<Mercado> mercados, MercadoComCotacaoConfiguravel vencedor,
                                       MercadoComCotacaoConfiguravel outroMercado) {
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(mercados, repositorio);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals("Compras tentadas no outro mercado", 0, outroMercado.chamadasCompra);
        assertTrue("O mercado esperado foi consultado", vencedor.chamadasCotacao > 0);
        assertEquals("Compras tentadas no mercado esperado", 1, vencedor.chamadasCompra);
        assertEquals(vencedor.nome, resultado.getMercadoVencedor());
        assertEquals(vencedor.protocolo, resultado.getProtocolo());
        verificaPedidoDaCompra(resultado, repositorio);
    }

    private static void verificaRodadaInterrompida(SistemaCompras sistema, RepositorioEmMemoria repositorio,
                                                    MercadoQueRegistraOperacoes mercadoA,
                                                    MercadoQueRegistraOperacoes mercadoB) {
        assertEquals("Consultas ao Mercado A", 1, mercadoA.chamadasCotacao);
        assertEquals("Consultas ao Mercado B", 0, mercadoB.chamadasCotacao);
        assertEquals("Compras tentadas no Mercado A", 0, mercadoA.chamadasCompra);
        assertEquals("Compras tentadas no Mercado B", 0, mercadoB.chamadasCompra);
        assertTrue("Nenhum pedido foi registrado", repositorio.todosSalvos().isEmpty());
        assertEquals("Listas pendentes", Map.of("ana", Map.of("LEI-0001", 2)), sistema.listas);
    }

    private static void verificaPedidoDaCompra(ResultadoRodada resultado, RepositorioEmMemoria repositorio) {
        List<Pedido> pedidosDaRodada = resultado.getPedidos();
        List<Pedido> pedidosPersistidos = repositorio.todosSalvos();
        assertEquals("Pedidos produzidos", 1, pedidosDaRodada.size());
        assertEquals("Pedidos persistidos", 1, pedidosPersistidos.size());

        Pedido pedidoDaRodada = pedidosDaRodada.get(0);
        Pedido pedidoPersistido = pedidosPersistidos.get(0);
        assertEquals("ana", pedidoPersistido.getCompradorId());
        assertEquals(resultado.getMercadoVencedor(), pedidoPersistido.getMercado());
        assertEquals(resultado.getProtocolo(), pedidoPersistido.getProtocolo());
        assertEquals(pedidoPersistido.getCompradorId(), pedidoDaRodada.getCompradorId());
        assertEquals(pedidoPersistido.getMercado(), pedidoDaRodada.getMercado());
        assertEquals(pedidoPersistido.getProtocolo(), pedidoDaRodada.getProtocolo());
    }

    private static final class MercadoComCotacaoConfiguravel implements Mercado {
        private final String nome;
        private final Map<String, BigDecimal> precos;
        private final String protocolo;
        private final RuntimeException falhaNaCotacao;
        private RuntimeException falhaLancada;
        private int chamadasCotacao;
        private int chamadasCompra;

        private MercadoComCotacaoConfiguravel(String nome, Map<String, BigDecimal> precos, String protocolo) {
            this(nome, precos, protocolo, null);
        }

        private MercadoComCotacaoConfiguravel(String nome, Map<String, BigDecimal> precos, String protocolo,
                                              RuntimeException falhaNaCotacao) {
            this.nome = nome;
            this.precos = precos;
            this.protocolo = protocolo;
            this.falhaNaCotacao = falhaNaCotacao;
        }

        @Override
        public String nome() {
            return nome;
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            chamadasCotacao++;
            if (falhaNaCotacao != null) {
                falhaLancada = falhaNaCotacao;
                throw falhaNaCotacao;
            }
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return BigDecimal.ZERO;
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            chamadasCompra++;
            return protocolo;
        }
    }

    private static final class MapaDePrecosComFalhaDeLeitura extends AbstractMap<String, BigDecimal> {
        private boolean falhaProduzida;

        @Override
        public BigDecimal get(Object chave) {
            throw falhaDeLeitura();
        }

        @Override
        public Set<Entry<String, BigDecimal>> entrySet() {
            throw falhaDeLeitura();
        }

        private IllegalStateException falhaDeLeitura() {
            falhaProduzida = true;
            return new IllegalStateException("Falha simulada durante a leitura dos precos");
        }
    }

    private static final class MercadoQueRegistraOperacoes implements Mercado {
        private final String nome;
        private final Map<String, BigDecimal> precos;
        private final String protocolo;
        private final boolean indisponivelNaCotacao;
        private final Error erroNaCotacao;
        private int chamadasCotacao;
        private int chamadasCompra;
        private boolean indisponibilidadeProduzida;

        private MercadoQueRegistraOperacoes(String nome, String precoUnitario, String protocolo,
                                           boolean indisponivelNaCotacao) {
            this(nome, precoUnitario, protocolo, indisponivelNaCotacao, null);
        }

        private MercadoQueRegistraOperacoes(String nome, String precoUnitario, String protocolo,
                                           Error erroNaCotacao) {
            this(nome, precoUnitario, protocolo, false, erroNaCotacao);
        }

        private MercadoQueRegistraOperacoes(String nome, String precoUnitario, String protocolo,
                                           boolean indisponivelNaCotacao, Error erroNaCotacao) {
            this.nome = nome;
            this.precos = Map.of("LEI-0001", new BigDecimal(precoUnitario));
            this.protocolo = protocolo;
            this.indisponivelNaCotacao = indisponivelNaCotacao;
            this.erroNaCotacao = erroNaCotacao;
        }

        @Override
        public String nome() {
            return nome;
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
                throws MercadoIndisponivelException {
            chamadasCotacao++;
            if (indisponivelNaCotacao) {
                indisponibilidadeProduzida = true;
                throw new MercadoIndisponivelException("Mercado indisponível durante a cotação");
            }
            if (erroNaCotacao != null) {
                throw erroNaCotacao;
            }
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return new BigDecimal("0.00");
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            chamadasCompra++;
            return protocolo;
        }
    }
}

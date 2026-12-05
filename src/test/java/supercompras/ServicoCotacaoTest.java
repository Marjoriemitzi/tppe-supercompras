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
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.regex.Pattern;

import org.junit.Test;

public class ServicoCotacaoTest {

    @Test
    public void registraUmaOcorrenciaJulPorMercadoDesqualificado() {
        MercadoComNomeObservavel a = new MercadoComNomeObservavel("A", "0.00");
        MercadoComNomeObservavel b = new MercadoComNomeObservavel("B", "2.00");
        b.cotacao.consultaFrete = () -> new BigDecimal("-1.00");

        List<LogRecord> registros = registraDesqualificacoes(a, b);

        assertTrue("A forneceu preço inválido", a.cotacao.operacoes.contains("A:precos"));
        assertEquals("B forneceu frete inválido", new BigDecimal("-1.00"), b.cotacao.freteRetornado);
        assertEquals("Registros JUL de duas desqualificações", 2, registros.size());
        for (LogRecord registro : registros) {
            assertEquals("Nível da desqualificação", Level.WARNING, registro.getLevel());
        }
    }

    @Test
    public void registraDesqualificacaoSemPermitirLogInjectionPeloNome() {
        String nomeExterno = "Mercado de teste\r\nMARCADOR-COTACAO";
        MercadoComNomeObservavel a = new MercadoComNomeObservavel("A", "0.00");
        a.consultaNome = () -> nomeExterno;

        List<LogRecord> registros = registraDesqualificacoes(a);

        assertEquals("Nome realmente devolvido pelo mercado", nomeExterno, a.nomeRetornado);
        assertTrue("A chegou a cotar preços com o nome informado", a.cotacao.operacoes.contains("A:precos"));
        verificaRegistroSeguro(registros, nomeExterno);
    }

    @Test
    public void registraFalhaOperacionalSemExporMensagemInsegura() {
        String mensagemExterna = "Falha externa de teste\r\nMARCADOR-COTACAO";
        RuntimeException falha = new IllegalStateException(mensagemExterna);
        MercadoComNomeObservavel a = new MercadoComNomeObservavel("A", "2.00");
        a.cotacao.consultaFrete = () -> { throw falha; };

        List<LogRecord> registros = registraDesqualificacoes(a);

        assertSame("Falha realmente lançada pelo frete", falha, a.cotacao.falhaLancadaNoFrete);
        verificaRegistroSeguro(registros, mensagemExterna);
    }

    @Test
    public void continuaComMercadoSaudavelQuandoOutroFalhaNoNome() {
        RuntimeException falha = new IllegalStateException("Falha simulada na consulta do nome");
        MercadoComNomeObservavel a = new MercadoComNomeObservavel("A", "2.00");
        a.consultaNome = () -> { throw falha; };

        verificaCompraAposConsulta(List.of(a), new MercadoComNomeObservavel("B", "5.00"));

        assertSame(falha, a.falhaNoNome);
        assertEquals("Consultas ao nome de A", 1, a.chamadasNome);
        assertTrue("Nenhuma operação adicional em A", a.cotacao.operacoes.isEmpty());
    }

    @Test
    public void naoRepeteConsultaAoNomeAoTratarFalhaOperacional() {
        MercadoComNomeObservavel a = new MercadoComNomeObservavel("A", "2.00");
        a.consultaNome = () -> a.nomeSomenteNaPrimeiraConsulta("Mercado A");
        MercadoIndisponivelException falha = new MercadoIndisponivelException("Frete indisponível");
        a.cotacao.consultaFrete = () -> { throw falha; };

        verificaCompraAposConsulta(List.of(a), new MercadoComNomeObservavel("B", "5.00"));

        assertSame(falha, a.cotacao.falhaLancadaNoFrete);
        assertEquals("Consultas ao nome de A", 1, a.chamadasNome);
        assertEquals(List.of("A:precos", "A:frete"), a.cotacao.operacoes);
    }

    @Test
    public void propagaAssertionErrorLancadoDuranteConsultaDoNome() {
        verificaErroNoNome(new AssertionError("Erro simulado na consulta do nome"));
    }

    @Test
    public void propagaOutOfMemoryErrorSimuladoDuranteConsultaDoNome() {
        verificaErroNoNome(new OutOfMemoryError("Erro simulado na consulta do nome"));
    }

    @Test
    public void reutilizaNomeValidadoSemConsultarMercadoNovamente() {
        String nome = " Mercado D'Ávila; Centro ";
        MercadoComNomeObservavel a = new MercadoComNomeObservavel("A", "2.00");
        a.consultaNome = () -> a.nomeSomenteNaPrimeiraConsulta(nome);

        ResultadoRodada resultado = verificaCompraAposConsulta(List.of(), a);

        assertEquals("Consultas ao nome do vencedor", 1, a.chamadasNome);
        assertEquals(nome, resultado.getMercadoVencedor());
        assertEquals(nome, resultado.getPedidos().get(0).getMercado());
    }

    @Test
    public void reutilizaFretePositivoValidadoSemConsultarMercadoNovamente() {
        BigDecimal frete = new BigDecimal("1.25");
        RodadaComFrete rodada = new RodadaComFrete(frete);
        rodada.mercadoA.consultaFrete = () -> {
            if (rodada.mercadoA.freteRetornado != null) {
                throw new AssertionError("Segunda consulta ao frete de A");
            }
            return frete;
        };

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        verificaOrdem(rodada.operacoes, "A:precos", "A:frete");
        verificaOrdem(rodada.operacoes, "A:frete", "A:compra");
        assertEquals("Consultas ao frete de A", 1L, rodada.operacoes.stream().filter("A:frete"::equals).count());
        verificaCompraComFrete(rodada, resultado, rodada.mercadoA, rodada.mercadoB);
        Pedido pedido = rodada.repositorio.todosSalvos().get(0);
        assertEquals("Frete do pedido", 0, frete.compareTo(pedido.getFrete()));
        assertEquals("Total do pedido", 0, new BigDecimal("5.25").compareTo(pedido.getTotal()));
    }

    @Test
    public void reutilizaPrecosCapturadosNaCompraENoRateio() {
        Map<String, BigDecimal> origem = new HashMap<>(precoDoLote("2.00"));
        RodadaComFrete rodada = new RodadaComFrete(origem, BigDecimal.ZERO);
        rodada.mercadoA.consultaFrete = () -> {
            origem.put("LEI-0001", new BigDecimal("999.00"));
            return BigDecimal.ZERO;
        };

        ResultadoRodada resultado = rodada.sistema.fecharRodada();

        assertEquals(precoDoLote("999.00"), origem);
        verificaOrdem(rodada.operacoes, "A:frete", "A:compra");
        verificaCompraComFrete(rodada, resultado, rodada.mercadoA, rodada.mercadoB);
        verificaPrecoOriginalNaCompra(rodada.mercadoA);
        Pedido pedido = rodada.repositorio.todosSalvos().get(0);
        assertEquals("Valor das duas unidades", 0,
                new BigDecimal("4.00").compareTo(pedido.getValoresPorSku().get("LEI-0001")));
        assertEquals("Total com frete zero", 0, new BigDecimal("4.00").compareTo(pedido.getTotal()));
    }

    @Test
    public void interrompeColetaSemComprarQuandoMercadoPosteriorLancaError() {
        RodadaComFrete rodada = new RodadaComFrete(BigDecimal.ZERO);
        AssertionError erro = new AssertionError("Erro simulado no frete de B");
        rodada.mercadoB.consultaFrete = () -> { throw erro; };

        assertSame(erro, assertThrows(AssertionError.class, rodada.sistema::fecharRodada));

        verificaOrdem(rodada.operacoes, "A:frete", "B:frete");
        verificaOrdem(rodada.operacoes, "B:precos", "B:frete");
        assertEquals("A completou a cotação", BigDecimal.ZERO, rodada.mercadoA.freteRetornado);
        assertSame(erro, rodada.mercadoB.falhaLancadaNoFrete);
        assertEquals("Compras de A", 0, rodada.mercadoA.chamadasCompra);
        assertEquals("Compras de B", 0, rodada.mercadoB.chamadasCompra);
        assertTrue("Nenhum pedido persistido", rodada.repositorio.todosSalvos().isEmpty());
        assertEquals(Map.of("ana", Map.of("LEI-0001", 2)), rodada.sistema.listas);
    }

    @Test
    public void desqualificaFreteNegativoMesmoQuandoInferiorAUmCentavo() {
        verificaRejeicaoDeFrete(new BigDecimal("-0.001"));
    }

    private static List<LogRecord> registraDesqualificacoes(MercadoComNomeObservavel... rejeitados) {
        List<MercadoComNomeObservavel> validos = new ArrayList<>();
        for (MercadoComNomeObservavel rejeitado : rejeitados) {
            validos.add(new MercadoComNomeObservavel(rejeitado.cotacao.id, "2.00"));
        }
        List<LogRecord> controle = capturaRegistrosDaRodada(validos);
        List<LogRecord> registros = capturaRegistrosDaRodada(List.of(rejeitados));
        // Subtrai ocorrências comuns às duas rodadas, preservando duplicatas da desqualificação.
        for (LogRecord esperado : controle) {
            for (int i = 0; i < registros.size(); i++) {
                LogRecord atual = registros.get(i);
                if (atual.getLevel().equals(esperado.getLevel())
                        && Objects.equals(atual.getLoggerName(), esperado.getLoggerName())
                        && Objects.equals(atual.getMessage(), esperado.getMessage())) {
                    registros.remove(i);
                    break;
                }
            }
        }
        return registros;
    }

    private static List<LogRecord> capturaRegistrosDaRodada(List<MercadoComNomeObservavel> concorrentes) {
        MercadoComNomeObservavel vencedor = new MercadoComNomeObservavel("Saudavel", "1.00");
        Logger raiz = Logger.getLogger("");
        CapturaJul captura = new CapturaJul();
        raiz.addHandler(captura);
        try {
            verificaCompraAposConsulta(concorrentes, vencedor);
            return captura.registros;
        } finally {
            raiz.removeHandler(captura);
            captura.close();
        }
    }

    private static void verificaRegistroSeguro(List<LogRecord> registros, String dadoExterno) {
        assertEquals("Registro JUL da desqualificação", 1, registros.size());
        LogRecord registro = registros.get(0);
        SimpleFormatter formatador = new SimpleFormatter();
        String mensagem = formatador.formatMessage(registro);
        assertNotNull("Mensagem do registro", mensagem);
        assertFalse("A mensagem formatada deve ocupar uma linha", Pattern.compile("\\R").matcher(mensagem).find());
        assertFalse("Dado externo bruto no texto da mensagem", registro.getMessage().contains(dadoExterno));
        if (registro.getParameters() != null) {
            for (Object parametro : registro.getParameters()) {
                assertFalse("Dado externo bruto nos parâmetros", String.valueOf(parametro).contains(dadoExterno));
            }
        }
        String saida = formatador.format(registro);
        assertFalse("Dado externo bruto na saída JUL, inclusive na causa", saida.contains(dadoExterno));
        assertFalse("Dado externo ocupa linha própria na saída JUL",
                saida.lines().anyMatch(linha -> linha.stripLeading().startsWith("MARCADOR-COTACAO")));
    }

    private static ResultadoRodada verificaCompraAposConsulta(List<MercadoComNomeObservavel> concorrentes,
                                                              MercadoComNomeObservavel vencedor) {
        List<Mercado> mercados = new ArrayList<>(concorrentes);
        mercados.add(vencedor);
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(mercados, repositorio);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada resultado = sistema.fecharRodada();

        for (MercadoComNomeObservavel concorrente : concorrentes) {
            assertTrue("Concorrente consultado", concorrente.chamadasNome > 0);
            assertEquals("Compras no concorrente", 0, concorrente.cotacao.chamadasCompra);
        }
        assertTrue("Vencedor consultado", vencedor.cotacao.operacoes.contains(vencedor.cotacao.id + ":precos"));
        assertEquals("Compras no vencedor", 1, vencedor.cotacao.chamadasCompra);
        assertEquals(vencedor.nomeRetornado, resultado.getMercadoVencedor());
        assertEquals(vencedor.cotacao.protocolo, resultado.getProtocolo());
        verificaPedidoDaCompra(resultado, repositorio);
        return resultado;
    }

    private static void verificaErroNoNome(Error erro) {
        MercadoComNomeObservavel a = new MercadoComNomeObservavel("A", "2.00");
        a.consultaNome = () -> { throw erro; };
        MercadoComNomeObservavel b = new MercadoComNomeObservavel("B", "5.00");
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria();
        SistemaCompras sistema = new SistemaCompras(List.of(a, b), repositorio);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));

        assertSame(erro, assertThrows(erro.getClass(), sistema::fecharRodada));

        assertEquals("Consultas ao nome de A", 1, a.chamadasNome);
        assertSame(erro, a.falhaNoNome);
        assertEquals("Compras de A", 0, a.cotacao.chamadasCompra);
        assertEquals("Compras de B", 0, b.cotacao.chamadasCompra);
        assertTrue("Nenhum pedido persistido", repositorio.todosSalvos().isEmpty());
        assertEquals(Map.of("ana", Map.of("LEI-0001", 2)), sistema.listas);
    }

    private static final class CapturaJul extends Handler {
        private final List<LogRecord> registros = new ArrayList<>();

        private CapturaJul() {
            setLevel(Level.ALL);
        }

        @Override
        public void publish(LogRecord registro) {
            if (isLoggable(registro)) {
                registros.add(registro);
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }

    private static final class MercadoComNomeObservavel implements Mercado {
        private final MercadoComFreteConfiguravel cotacao;
        private Supplier<String> consultaNome;
        private int chamadasNome;
        private String nomeRetornado;
        private Throwable falhaNoNome;

        private MercadoComNomeObservavel(String id, String preco) {
            cotacao = new MercadoComFreteConfiguravel(id, precoDoLote(preco), BigDecimal.ZERO, new ArrayList<>());
            consultaNome = cotacao::nome;
        }

        private String nomeSomenteNaPrimeiraConsulta(String nome) {
            if (chamadasNome > 1) {
                throw new AssertionError("Segunda consulta ao nome de " + cotacao.id);
            }
            return nome;
        }

        @Override
        public String nome() {
            chamadasNome++;
            try {
                nomeRetornado = consultaNome.get();
                return nomeRetornado;
            } catch (RuntimeException | Error falha) {
                falhaNoNome = falha;
                throw falha;
            }
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> lote) {
            return cotacao.cotarPrecosUnitarios(lote);
        }

        @Override
        public BigDecimal frete(Map<String, Integer> lote) throws MercadoIndisponivelException {
            return cotacao.frete(lote);
        }

        @Override
        public String comprar(Map<String, Integer> lote, Map<String, BigDecimal> precos) {
            return cotacao.comprar(lote, precos);
        }
    }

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

package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.util.AbstractMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

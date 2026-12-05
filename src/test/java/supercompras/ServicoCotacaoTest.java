package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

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

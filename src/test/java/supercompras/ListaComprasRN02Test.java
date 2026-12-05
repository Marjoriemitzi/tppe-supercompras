package supercompras;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.*;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.Assert.*;

public class ListaComprasRN02Test {

    private SistemaCompras sistema;
    private Logger rootLogger;
    private HandlerMemoria handler;

    private static class HandlerMemoria extends Handler {
        final List<LogRecord> registros = new ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            if (record != null) {
                registros.add(record);
            }
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
    }

    private static class MercadoStub implements Mercado {
        Map<String, Integer> ultimoLoteRecebido;

        @Override
        public String nome() {
            return "MercadoTeste";
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            this.ultimoLoteRecebido = new LinkedHashMap<>(itens);
            Map<String, BigDecimal> precos = new HashMap<>();
            for (String sku : itens.keySet()) {
                precos.put(sku, new BigDecimal("10.00"));
            }
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return BigDecimal.ZERO;
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precos) {
            return "PROT-1";
        }
    }

    private static class RepoStub implements PedidoRepositorio {
        @Override
        public void salvar(Pedido pedido) {}

        @Override
        public List<Pedido> buscarPorComprador(String compradorId) {
            return Collections.emptyList();
        }
    }

    private MercadoStub mercado;

    @Before
    public void setUp() {
        mercado = new MercadoStub();
        sistema = new SistemaCompras(Collections.singletonList(mercado), new RepoStub());
        rootLogger = Logger.getLogger("");
        handler = new HandlerMemoria();
        rootLogger.addHandler(handler);
    }

    @After
    public void tearDown() {
        rootLogger.removeHandler(handler);
    }

    private void assertRejeitaComLogSeguro(Runnable acao, String dadoSensivel) {
        try {
            acao.run();
            fail("Deveria lancar EntradaInvalidaException");
        } catch (EntradaInvalidaException e) {
            assertNotNull(e.getMessage());
            if (dadoSensivel != null && !dadoSensivel.isEmpty()) {
                assertFalse("Mensagem da excecao nao pode vazar entrada rejeitada",
                        e.getMessage().contains(dadoSensivel));
            }
        }
        assertFalse("Rejeicao deve ser registrada em log", handler.registros.isEmpty());
        LogRecord ultimo = handler.registros.get(handler.registros.size() - 1);
        assertTrue("Log deve ter nivel WARNING ou superior",
                ultimo.getLevel().intValue() >= Level.WARNING.intValue());
        assertFalse("Log nao pode ter quebra de linha",
                ultimo.getMessage().contains("\n") || ultimo.getMessage().contains("\r"));
        if (dadoSensivel != null && !dadoSensivel.isEmpty()) {
            assertFalse("Log nao pode vazar entrada bruta",
                    ultimo.getMessage().contains(dadoSensivel));
        }
    }

    @Test
    public void deveRejeitarMapaNulo() {
        assertRejeitaComLogSeguro(() -> sistema.receberLista("ana", null), null);
    }

    @Test
    public void deveRejeitarMapaVazio() {
        assertRejeitaComLogSeguro(() -> sistema.receberLista("ana", new HashMap<>()), null);
    }

    @Test
    public void deveRejeitarMapaComMaisDe20Itens() {
        Map<String, Integer> itens = new LinkedHashMap<>();
        for (int i = 1; i <= 21; i++) {
            itens.put(String.format("SKU-%04d", i), 1);
        }
        assertRejeitaComLogSeguro(() -> sistema.receberLista("ana", itens), "SKU-0021");
    }

    @Test
    public void deveAceitarMapaComExatamente20Itens() {
        Map<String, Integer> itens = new LinkedHashMap<>();
        for (int i = 1; i <= 20; i++) {
            itens.put(String.format("SKU-%04d", i), 1);
        }
        sistema.receberLista("ana", itens);
    }

    @Test
    public void deveRejeitarChaveNulaOuValorNulo() {
        Map<String, Integer> comChaveNula = new HashMap<>();
        comChaveNula.put(null, 2);
        assertRejeitaComLogSeguro(() -> sistema.receberLista("ana", comChaveNula), null);

        Map<String, Integer> comValorNulo = new HashMap<>();
        comValorNulo.put("LEI-0001", null);
        assertRejeitaComLogSeguro(() -> sistema.receberLista("ana", comValorNulo), "LEI-0001");
    }

    @Test
    public void deveRejeitarSkuForaDoPadraoAscii() {
        String[] skusInvalidos = {
                "lei-0001",        // minusculas
                "LE-0001",         // 2 letras
                "LEIT-0001",       // 4 letras
                "LEI-001",         // 3 digitos
                "LEI-00001",       // 5 digitos
                "LEI0001",         // sem hifen
                "LÉI-0001",        // acento nao-ASCII
                "LEI-0001\nINJECT" // quebra de linha
        };
        for (String sku : skusInvalidos) {
            handler.registros.clear();
            Map<String, Integer> itens = Collections.singletonMap(sku, 1);
            assertRejeitaComLogSeguro(() -> sistema.receberLista("ana", itens), sku);
        }
    }

    @Test
    public void deveRejeitarQuantidadeMenorQue1OuMaiorQue999() {
        assertRejeitaComLogSeguro(
                () -> sistema.receberLista("ana", Collections.singletonMap("LEI-0001", 0)),
                "LEI-0001");
        assertRejeitaComLogSeguro(
                () -> sistema.receberLista("ana", Collections.singletonMap("LEI-0001", -5)),
                "LEI-0001");
        assertRejeitaComLogSeguro(
                () -> sistema.receberLista("ana", Collections.singletonMap("LEI-0001", 1000)),
                "LEI-0001");
    }

    @Test
    public void deveRejeitarSegundaListaDoMesmoCompradorNaMesmaRodada() {
        sistema.receberLista("ana", Collections.singletonMap("LEI-0001", 2));
        assertRejeitaComLogSeguro(
                () -> sistema.receberLista("ana", Collections.singletonMap("ARR-0002", 1)),
                "ARR-0002");
    }

    @Test
    public void falhaNaValidacaoNaoDeveDeixarRastroECompradorContinuaLivre() {
        assertRejeitaComLogSeguro(
                () -> sistema.receberLista("ana", Collections.singletonMap("INVALIDO", 1)),
                "INVALIDO");

        // Mesmo comprador deve conseguir enviar uma lista valida depois da rejeicao
        sistema.receberLista("ana", Collections.singletonMap("LEI-0001", 3));
        sistema.fecharRodada();
        assertEquals(Integer.valueOf(3), mercado.ultimoLoteRecebido.get("LEI-0001"));
    }

    @Test
    public void ataqueMutacaoPosteriorNoMapaNaoDeveAlterarListaGuardada() {
        Map<String, Integer> mapaMutavel = new HashMap<>();
        mapaMutavel.put("LEI-0001", 2);

        sistema.receberLista("ana", mapaMutavel);

        // Atacante tenta alterar o mapa depois de enviar
        mapaMutavel.put("LEI-0001", 999);
        mapaMutavel.put("HACK-9999", 500);

        sistema.fecharRodada();
        assertEquals(1, mercado.ultimoLoteRecebido.size());
        assertEquals(Integer.valueOf(2), mercado.ultimoLoteRecebido.get("LEI-0001"));
        assertFalse(mercado.ultimoLoteRecebido.containsKey("HACK-9999"));
    }

    @Test
    public void ataqueMapaMaliciosoQueMudaValoresEntreLeiturasNaoDeveBurlarValidacao() {
        // Mapa hostil
        Map<String, Integer> mapaHostil = new AbstractMap<String, Integer>() {
            private int chamadas = 0;

            @Override
            public Set<Entry<String, Integer>> entrySet() {
                chamadas++;
                if (chamadas == 1) {
                    return Collections.singleton(new SimpleEntry<>("LEI-0001", 2));
                }
                return Collections.singleton(new SimpleEntry<>("HACK-INV", -99));
            }
        };

        sistema.receberLista("ana", mapaHostil);
        sistema.fecharRodada();

        assertEquals(1, mercado.ultimoLoteRecebido.size());
        assertEquals(Integer.valueOf(2), mercado.ultimoLoteRecebido.get("LEI-0001"));
    }
}
package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** RN-08: compra com fail-over entre as cotações válidas, em ordem crescente */
public class ServicoCompraTest {

    private static final Map<String, Integer> LOTE = Map.of("LEI-0001", 2, "ARR-0001", 1);

    private final ServicoCompra servico = new ServicoCompra();

    private static MercadoFalso mercado(String nome, String protocolo) {
        return new MercadoFalso(nome).comProtocolo(protocolo);
    }

    private static ServicoCompra.Candidato candidato(Mercado m) {
        return new ServicoCompra.Candidato(m, Map.of(
                "LEI-0001", new BigDecimal("5.00"),
                "ARR-0001", new BigDecimal("20.00")));
    }

    @Test
    public void compraNoPrimeiroCandidatoQuandoEleAceita() {
        MercadoFalso a = mercado("Mercado A", "PROT-A");
        MercadoFalso b = mercado("Mercado B", "PROT-B");

        ServicoCompra.CompraRealizada compra =
                servico.comprar(LOTE, List.of(candidato(a), candidato(b)));

        assertSame(a, compra.mercado());
        assertEquals("PROT-A", compra.protocolo());
        assertEquals(1, a.getChamadasComprar());
        assertEquals("nunca compra de dois mercados", 0, b.getChamadasComprar());
    }

    @Test
    public void tentaOProximoQuandoMercadoFicaIndisponivelNaCompra() {
        MercadoFalso a = mercado("Mercado A", "PROT-A")
                .falhandoNaCompra(new MercadoIndisponivelException("fora do ar"));
        MercadoFalso b = mercado("Mercado B", "PROT-B");

        ServicoCompra.CompraRealizada compra =
                servico.comprar(LOTE, List.of(candidato(a), candidato(b)));

        assertSame(b, compra.mercado());
        assertEquals("PROT-B", compra.protocolo());
        assertEquals(1, a.getChamadasComprar());
        assertEquals(1, b.getChamadasComprar());
    }

    @Test
    public void tentaOProximoQuandoMercadoLancaRuntimeExceptionNaCompra() {
        MercadoFalso a = mercado("Mercado A", "PROT-A")
                .falhandoNaCompra(new IllegalStateException("bug do mercado"));
        MercadoFalso b = mercado("Mercado B", "PROT-B");

        ServicoCompra.CompraRealizada compra =
                servico.comprar(LOTE, List.of(candidato(a), candidato(b)));

        assertSame(b, compra.mercado());
        assertEquals("PROT-B", compra.protocolo());
    }

    @Test
    public void tentaOProximoQuandoProtocoloVemNulo() {
        MercadoFalso a = mercado("Mercado A", null);
        MercadoFalso b = mercado("Mercado B", "PROT-B");

        ServicoCompra.CompraRealizada compra =
                servico.comprar(LOTE, List.of(candidato(a), candidato(b)));

        assertSame(b, compra.mercado());
        assertEquals("PROT-B", compra.protocolo());
    }

    @Test
    public void tentaOProximoQuandoProtocoloVemEmBranco() {
        MercadoFalso a = mercado("Mercado A", "   ");
        MercadoFalso b = mercado("Mercado B", "PROT-B");

        ServicoCompra.CompraRealizada compra =
                servico.comprar(LOTE, List.of(candidato(a), candidato(b)));

        assertSame(b, compra.mercado());
        assertEquals("PROT-B", compra.protocolo());
    }

    @Test
    public void paraNoPrimeiroQueAceitaMesmoDepoisDeUmaFalha() {
        MercadoFalso a = mercado("Mercado A", null);
        MercadoFalso b = mercado("Mercado B", "PROT-B");
        MercadoFalso c = mercado("Mercado C", "PROT-C");

        servico.comprar(LOTE, List.of(candidato(a), candidato(b), candidato(c)));

        assertEquals(1, b.getChamadasComprar());
        assertEquals("nunca compra de dois mercados", 0, c.getChamadasComprar());
    }

    @Test
    public void naoTentaOMesmoMercadoDuasVezes() {
        MercadoFalso a = mercado("Mercado A", null);
        MercadoFalso b = mercado("Mercado B", "PROT-B");

        ServicoCompra.CompraRealizada compra =
                servico.comprar(LOTE, List.of(candidato(a), candidato(a), candidato(b)));

        assertEquals(1, a.getChamadasComprar());
        assertSame(b, compra.mercado());
    }

    @Test(expected = SemCotacaoValidaException.class)
    public void lancaSemCotacaoValidaQuandoNaoHaCandidatos() {
        servico.comprar(LOTE, List.of());
    }

    @Test
    public void lancaCompraNaoRealizadaQuandoTodosFalhamTentandoCadaUmUmaVez() {
        MercadoFalso a = mercado("Mercado A", null);
        MercadoFalso b = mercado("Mercado B", "PROT-B")
                .falhandoNaCompra(new MercadoIndisponivelException("fora do ar"));
        MercadoFalso c = mercado("Mercado C", "PROT-C")
                .falhandoNaCompra(new RuntimeException("bug"));

        try {
            servico.comprar(LOTE, List.of(candidato(a), candidato(b), candidato(c)));
            fail("deveria lancar CompraNaoRealizadaException");
        } catch (CompraNaoRealizadaException esperado) {
            assertEquals(1, a.getChamadasComprar());
            assertEquals(1, b.getChamadasComprar());
            assertEquals(1, c.getChamadasComprar());
        }
    }

    @Test
    public void propagaErrorSemTentarOutroMercado() {
        MercadoFalso a = mercado("Mercado A", "PROT-A")
                .falhandoNaCompra(new OutOfMemoryError("simulado"));
        MercadoFalso b = mercado("Mercado B", "PROT-B");

        try {
            servico.comprar(LOTE, List.of(candidato(a), candidato(b)));
            fail("Error deveria propagar");
        } catch (OutOfMemoryError esperado) {
            assertEquals(0, b.getChamadasComprar());
        }
    }

    @Test
    public void entregaAoMercadoSomenteOsPrecosDosSkusDoLote() {
        MercadoQueGuardaArgumentos m = new MercadoQueGuardaArgumentos();
        Map<String, BigDecimal> precosComSobra = Map.of(
                "LEI-0001", new BigDecimal("5.00"),
                "ARR-0001", new BigDecimal("20.00"),
                "FORA-0001", new BigDecimal("1.00"));

        servico.comprar(LOTE, List.of(new ServicoCompra.Candidato(m, precosComSobra)));

        assertEquals(LOTE.keySet(), m.precosRecebidos.keySet());
        assertFalse(m.precosRecebidos.containsKey("FORA-0001"));
        assertEquals(LOTE, m.loteRecebido);
    }

    @Test
    public void mapasEntreguesAoMercadoSaoImutaveis() {
        MercadoQueGuardaArgumentos m = new MercadoQueGuardaArgumentos();

        servico.comprar(LOTE, List.of(candidato(m)));

        try {
            m.loteRecebido.put("HCK-9999", 1);
            fail("lote entregue ao mercado deveria ser imutavel");
        } catch (UnsupportedOperationException esperado) {
        }
        try {
            m.precosRecebidos.put("HCK-9999", BigDecimal.ONE);
            fail("precos entregues ao mercado deveriam ser imutaveis");
        } catch (UnsupportedOperationException esperado) {
        }
    }

    @Test
    public void mercadoQueTentaAlterarOsMapasNaCompraNaoContaminaACompra() {
        MercadoFalso hostil = mercado("Mercado A", "PROT-A").tentandoMutarMapasNaCompra();
        MercadoFalso b = mercado("Mercado B", "PROT-B");

        ServicoCompra.CompraRealizada compra =
                servico.comprar(LOTE, List.of(candidato(hostil), candidato(b)));

        assertSame(b, compra.mercado());
        assertFalse(compra.precos().containsKey("HCK-9999"));
        assertEquals(LOTE.keySet(), compra.precos().keySet());
    }

    /** Duble que guarda os mapas recebidos em comprar() para inspecionar */
    private static final class MercadoQueGuardaArgumentos implements Mercado {
        Map<String, Integer> loteRecebido;
        Map<String, BigDecimal> precosRecebidos;

        @Override
        public String nome() {
            return "Mercado Espiao";
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            throw new AssertionError("ServicoCompra nao deve cotar");
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            throw new AssertionError("ServicoCompra nao deve pedir frete");
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            loteRecebido = itens;
            precosRecebidos = precosUnitarios;
            return "PROT-ESPIAO";
        }
    }
}
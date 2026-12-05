package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.Test;

public class IntegracaoEncerramentoH2Test {

    private Connection abrirConexaoH2() throws Exception {
        String nome = "integracao_" + UUID.randomUUID().toString().replace("-", "");
        return DriverManager.getConnection("jdbc:h2:mem:" + nome + ";DB_CLOSE_DELAY=-1");
    }

    @Test
    public void deveIntegrarRodadaCompletaComPedidoRepositorioJdbcEmH2() throws Exception {
        try (Connection c = abrirConexaoH2()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            MercadoFalso mercado = new MercadoFalso("Mercado Integrado")
                    .comPreco("LEI-0001", "5.00")
                    .comPreco("ARR-0002", "8.00")
                    .comFrete("6.00")
                    .comProtocolo("PROT-INT-1");
            SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

            sistema.receberLista("ana", Map.of("LEI-0001", 2));
            sistema.receberLista("bia", Map.of("ARR-0002", 1, "LEI-0001", 1));

            ResultadoRodada resultado = sistema.fecharRodada();

            assertEquals("Mercado Integrado", resultado.getMercadoVencedor());
            assertEquals("PROT-INT-1", resultado.getProtocolo());
            assertEquals(2, resultado.getPedidos().size());
            assertTrue(sistema.listas.isEmpty());
            assertFalse(c.isClosed());
            assertTrue(c.getAutoCommit());

            List<Pedido> pedidosAna = repo.buscarPorComprador("ana");
            assertEquals(1, pedidosAna.size());
            assertEquals("PROT-INT-1-ana", pedidosAna.get(0).getId());
            assertEquals(Integer.valueOf(2), pedidosAna.get(0).getItens().get("LEI-0001"));
            assertEquals(0, new BigDecimal("10.00").compareTo(pedidosAna.get(0).getSubtotal()));

            List<Pedido> pedidosBia = repo.buscarPorComprador("bia");
            assertEquals(1, pedidosBia.size());
            assertEquals(2, pedidosBia.get(0).getItens().size());
            assertEquals(0, new BigDecimal("13.00").compareTo(pedidosBia.get(0).getSubtotal()));
        }
    }

    @Test
    public void devePreservarNomeHostilDeMercadoPontaAPontaNoH2SemSqlInjection() throws Exception {
        try (Connection c = abrirConexaoH2()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            String nomeHostil = "Mercado 'Bom'; DROP TABLE pedido; --";
            MercadoFalso mercado = new MercadoFalso(nomeHostil)
                    .comPreco("LEI-0001", "4.50")
                    .comFrete("0.00")
                    .comProtocolo("PROT-SQLI-1");
            SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

            sistema.receberLista("ana", Map.of("LEI-0001", 2));
            sistema.fecharRodada();

            List<Pedido> salvos = repo.buscarPorComprador("ana");
            assertEquals(1, salvos.size());
            assertEquals(nomeHostil, salvos.get(0).getMercado());
            assertTrue(repo.buscarPorComprador("' OR '1'='1").isEmpty());
        }
    }

    @Test
    public void deveSalvarDemaisPedidosNoH2QuandoUmPedidoFalhaPorChaveDuplicada() throws Exception {
        try (Connection c = abrirConexaoH2()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            MercadoFalso mercado = new MercadoFalso("Mercado Duplicado")
                    .comPreco("LEI-0001", "5.00")
                    .comFrete("2.00")
                    .comProtocolo("PROT-COLISAO");
            SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

            sistema.receberLista("ana", Map.of("LEI-0001", 1));
            sistema.fecharRodada();

            sistema.receberLista("ana", Map.of("LEI-0001", 2));
            sistema.receberLista("carlos", Map.of("LEI-0001", 3));

            PersistenciaException ex = assertThrows(PersistenciaException.class, sistema::fecharRodada);

            assertTrue(sistema.listas.isEmpty());
            assertTrue(ex.getMessage().contains("PROT-COLISAO"));
            assertTrue(ex.getMessage().contains("Mercado Duplicado"));
            assertNotNull(ex.getCause());
            assertTrue(c.getAutoCommit());
            assertFalse(c.isClosed());

            assertEquals(1, repo.buscarPorComprador("ana").size());
            assertEquals(Integer.valueOf(1), repo.buscarPorComprador("ana").get(0).getItens().get("LEI-0001"));
            assertEquals(1, repo.buscarPorComprador("carlos").size());
            assertEquals(Integer.valueOf(3), repo.buscarPorComprador("carlos").get(0).getItens().get("LEI-0001"));
        }
    }

    @Test
    public void deveRecuperarRodadaAposFalhaDeCompraEEncerrarCorretamenteComH2() throws Exception {
        try (Connection c = abrirConexaoH2()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            MercadoFalso mercado = new MercadoFalso("Mercado Ciclo")
                    .comPreco("LEI-0001", "3.00")
                    .comFrete("0.00")
                    .falhandoNaCompra(new MercadoIndisponivelException("offline"));
            SistemaCompras sistema = new SistemaCompras(List.of(mercado), repo);

            sistema.receberLista("ana", Map.of("LEI-0001", 2));
            assertThrows(CompraNaoRealizadaException.class, sistema::fecharRodada);
            assertTrue(repo.buscarPorComprador("ana").isEmpty());
            assertEquals(1, sistema.listas.size());

            mercado.falhandoNaCompra(null).comProtocolo("PROT-OK-2");
            ResultadoRodada resultado = sistema.fecharRodada();

            assertEquals("PROT-OK-2", resultado.getProtocolo());
            assertEquals(1, repo.buscarPorComprador("ana").size());
            assertTrue(sistema.listas.isEmpty());
            assertThrows(IllegalStateException.class, sistema::fecharRodada);
        }
    }
}

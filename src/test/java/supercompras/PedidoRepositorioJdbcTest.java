package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

public class PedidoRepositorioJdbcTest {

    private Connection abrirConexaoEmMemoria() throws Exception {
        String nomeBanco = "teste_" + UUID.randomUUID().toString().replace("-", "");
        return DriverManager.getConnection("jdbc:h2:mem:" + nomeBanco + ";DB_CLOSE_DELAY=-1");
    }

    private Pedido criarPedido(String id, String compradorId, String mercado, String protocolo) {
        Pedido p = new Pedido();
        p.setId(id);
        p.setCompradorId(compradorId);
        p.setMercado(mercado);
        p.setProtocolo(protocolo);

        Map<String, Integer> itens = new LinkedHashMap<>();
        itens.put("LEI-0001", 2);
        itens.put("ARR-0002", 1);
        p.setItens(itens);

        Map<String, BigDecimal> valores = new LinkedHashMap<>();
        valores.put("LEI-0001", new BigDecimal("10.00"));
        valores.put("ARR-0002", new BigDecimal("7.50"));
        p.setValoresPorSku(valores);

        p.setSubtotal(new BigDecimal("17.50"));
        p.setFrete(new BigDecimal("2.50"));
        p.setTotal(new BigDecimal("20.00"));
        return p;
    }

    @Test
    public void deveSalvarERecuperarPedidoPorCompradorEmH2() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            Pedido pedido = criarPedido("PROT-1-ana", "ana", "Mercado Central", "PROT-1");

            repo.salvar(pedido);

            List<Pedido> encontrados = repo.buscarPorComprador("ana");
            assertEquals(1, encontrados.size());

            Pedido salvo = encontrados.get(0);
            assertEquals("PROT-1-ana", salvo.getId());
            assertEquals("ana", salvo.getCompradorId());
            assertEquals("Mercado Central", salvo.getMercado());
            assertEquals("PROT-1", salvo.getProtocolo());
            assertEquals(Integer.valueOf(2), salvo.getItens().get("LEI-0001"));
            assertEquals(Integer.valueOf(1), salvo.getItens().get("ARR-0002"));
            assertEquals(0, new BigDecimal("10.00").compareTo(salvo.getValoresPorSku().get("LEI-0001")));
            assertEquals(0, new BigDecimal("7.50").compareTo(salvo.getValoresPorSku().get("ARR-0002")));
            assertEquals(0, new BigDecimal("17.50").compareTo(salvo.getSubtotal()));
            assertEquals(0, new BigDecimal("2.50").compareTo(salvo.getFrete()));
            assertEquals(0, new BigDecimal("20.00").compareTo(salvo.getTotal()));
        }
    }

    @Test
    public void deveRetornarListaVaziaQuandoCompradorNaoPossuiPedidos() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);

            List<Pedido> encontrados = repo.buscarPorComprador("comprador-inexistente");

            assertTrue(encontrados.isEmpty());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void deveRejeitarConexaoNulaNoConstrutor() {
        new PedidoRepositorioJdbc(null);
    }

    @Test
    public void deveSalvarEPreservarLiteralmenteNomeDeMercadoComPayloadSqlInjection() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            Pedido pedidoNormal = criarPedido("PROT-0-bia", "bia", "Mercado Seguro", "PROT-0");
            repo.salvar(pedidoNormal);

            String mercadoHostil = "Mercado'; DROP TABLE pedido; --";
            String protocoloHostil = "P'1; DELETE FROM pedido_item; --";
            Pedido pedidoHostil = criarPedido("PROT-H-ana", "ana", mercadoHostil, protocoloHostil);

            repo.salvar(pedidoHostil);

            List<Pedido> pedidosAna = repo.buscarPorComprador("ana");
            assertEquals(1, pedidosAna.size());
            assertEquals(mercadoHostil, pedidosAna.get(0).getMercado());
            assertEquals(protocoloHostil, pedidosAna.get(0).getProtocolo());
            assertEquals(2, pedidosAna.get(0).getItens().size());

            List<Pedido> pedidosBia = repo.buscarPorComprador("bia");
            assertEquals(1, pedidosBia.size());
            assertEquals("Mercado Seguro", pedidosBia.get(0).getMercado());
        }
    }

    @Test
    public void deveProtegerBuscarPorCompradorContraSqlInjectionEEntradaNula() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            repo.salvar(criarPedido("PROT-1-ana", "ana", "Mercado A", "PROT-1"));
            repo.salvar(criarPedido("PROT-1-bia", "bia", "Mercado A", "PROT-1"));

            assertTrue(repo.buscarPorComprador("' OR '1'='1").isEmpty());
            assertTrue(repo.buscarPorComprador("ana'; DROP TABLE pedido; --").isEmpty());
            assertTrue(repo.buscarPorComprador(null).isEmpty());

            assertEquals(1, repo.buscarPorComprador("ana").size());
            assertEquals(1, repo.buscarPorComprador("bia").size());
        }
    }

    @Test
    public void deveLancarPersistenciaExceptionComCausaQuandoConexaoEstiverFechadaNoConstrutor() throws Exception {
        Connection c = abrirConexaoEmMemoria();
        c.close();

        PersistenciaException ex = assertThrows(PersistenciaException.class, () -> new PedidoRepositorioJdbc(c));
        assertNotNull(ex.getCause());
        assertTrue(ex.getCause() instanceof SQLException);
    }

    @Test
    public void deveLancarPersistenciaExceptionComCausaQuandoConexaoEstiverFechadaNaBusca() throws Exception {
        Connection c = abrirConexaoEmMemoria();
        PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
        c.close();

        PersistenciaException ex = assertThrows(PersistenciaException.class, () -> repo.buscarPorComprador("ana"));
        assertNotNull(ex.getCause());
        assertTrue(ex.getCause() instanceof SQLException);
    }

    @Test
    public void deveFazerRollbackCompletoQuandoInsercaoDeItemFalhar() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            Pedido pedidoInconsistente = criarPedido("PROT-FAIL-ana", "ana", "Mercado A", "PROT-FAIL");
            pedidoInconsistente.getValoresPorSku().put("ARR-0002", null);

            PersistenciaException ex = assertThrows(PersistenciaException.class, () -> repo.salvar(pedidoInconsistente));
            assertNotNull(ex.getCause());
            assertTrue(repo.buscarPorComprador("ana").isEmpty());
        }
    }

    @Test
    public void deveRestaurarAutoCommitTrueAposSucessoEFalha() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            assertTrue(c.getAutoCommit());
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);

            repo.salvar(criarPedido("PROT-AC-ana", "ana", "Mercado A", "PROT-AC"));
            assertTrue(c.getAutoCommit());

            Pedido invalido = criarPedido("PROT-AC-bia", "bia", "Mercado A", "PROT-AC");
            invalido.getValoresPorSku().put("ARR-0002", null);
            assertThrows(PersistenciaException.class, () -> repo.salvar(invalido));
            assertTrue(c.getAutoCommit());
        }
    }

    @Test
    public void devePreservarTransacaoExternaEReverterApenasPedidoFalhoComSavepoint() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            c.setAutoCommit(false);

            repo.salvar(criarPedido("PROT-EXT-ana", "ana", "Mercado A", "PROT-EXT"));
            assertFalse(c.getAutoCommit());

            Pedido invalido = criarPedido("PROT-EXT-bia", "bia", "Mercado A", "PROT-EXT");
            invalido.getValoresPorSku().put("ARR-0002", null);
            assertThrows(PersistenciaException.class, () -> repo.salvar(invalido));

            assertFalse(c.getAutoCommit());
            assertEquals(1, repo.buscarPorComprador("ana").size());
            assertTrue(repo.buscarPorComprador("bia").isEmpty());

            c.rollback();
            assertTrue(repo.buscarPorComprador("ana").isEmpty());
        }
    }

    @Test
    public void deveFecharTodosOsRecursosJdbcSemFecharAConexao() throws Exception {
        AtomicInteger conexoesFechadas = new AtomicInteger();
        AtomicInteger recursosAbertos = new AtomicInteger();
        AtomicInteger recursosFechados = new AtomicInteger();

        try (Connection real = abrirConexaoEmMemoria()) {
            Connection monitorada = criarConexaoMonitorada(real, conexoesFechadas, recursosAbertos, recursosFechados);
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(monitorada);

            repo.salvar(criarPedido("PROT-RES-ana", "ana", "Mercado A", "PROT-RES"));
            List<Pedido> encontrados = repo.buscarPorComprador("ana");
            assertEquals(1, encontrados.size());

            Pedido invalido = criarPedido("PROT-RES-err", "bia", "Mercado A", "PROT-RES");
            invalido.getValoresPorSku().put("ARR-0002", null);
            assertThrows(PersistenciaException.class, () -> repo.salvar(invalido));

            assertFalse(real.isClosed());
            assertEquals(0, conexoesFechadas.get());
            assertTrue(recursosAbertos.get() > 0);
            assertEquals(recursosAbertos.get(), recursosFechados.get());
        }
    }

    @Test
    public void deveRetornarColecoesImutaveisEEscalaMonetariaDoisNaBusca() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            repo.salvar(criarPedido("PROT-IMM-ana", "ana", "Mercado A", "PROT-IMM"));

            List<Pedido> pedidos = repo.buscarPorComprador("ana");
            assertEquals(1, pedidos.size());
            Pedido salvo = pedidos.get(0);

            assertEquals(2, salvo.getSubtotal().scale());
            assertEquals(2, salvo.getFrete().scale());
            assertEquals(2, salvo.getTotal().scale());
            assertEquals(2, salvo.getValoresPorSku().get("LEI-0001").scale());

            assertThrows(UnsupportedOperationException.class, () -> pedidos.add(new Pedido()));
            assertThrows(UnsupportedOperationException.class, () -> salvo.getItens().put("HCK-0001", 1));
            assertThrows(UnsupportedOperationException.class,
                    () -> salvo.getValoresPorSku().put("HCK-0001", BigDecimal.ONE));
        }
    }

    @Test
    public void devePreservarCaracteresHostisEspeciaisEQuebrasDeLinhaLiteralmente() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            String nomeHostil = "O'Reilly & Co. /* comentario */ \\ \"aspas\"\nsegunda-linha\t' OR 1=1 --";
            String protocoloHostil = "PROT-'\"\\;\r\n--DROP";
            Pedido pedido = criarPedido("PROT-ESP-ana", "ana", nomeHostil, protocoloHostil);

            repo.salvar(pedido);

            List<Pedido> encontrados = repo.buscarPorComprador("ana");
            assertEquals(1, encontrados.size());
            assertEquals(nomeHostil, encontrados.get(0).getMercado());
            assertEquals(protocoloHostil, encontrados.get(0).getProtocolo());
        }
    }

    @Test
    public void deveLancarPersistenciaExceptionAoTentarSalvarChaveDuplicadaSemCorromperRegistroOriginal() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            repo.salvar(criarPedido("PROT-DUP-ana", "ana", "Mercado Original", "PROT-DUP"));

            Pedido duplicado = criarPedido("PROT-DUP-ana", "ana", "Mercado Invasor", "PROT-DUP");
            PersistenciaException ex = assertThrows(PersistenciaException.class, () -> repo.salvar(duplicado));

            assertNotNull(ex.getCause());
            assertTrue(c.getAutoCommit());
            assertFalse(c.isClosed());

            List<Pedido> encontrados = repo.buscarPorComprador("ana");
            assertEquals(1, encontrados.size());
            assertEquals("Mercado Original", encontrados.get(0).getMercado());
        }
    }

    @Test
    public void deveRejeitarPedidoNuloEPermitirReinstanciamentoIdempotenteNaMesmaConexao() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo1 = new PedidoRepositorioJdbc(c);
            assertThrows(IllegalArgumentException.class, () -> repo1.salvar(null));

            repo1.salvar(criarPedido("PROT-IDEM-ana", "ana", "Mercado A", "PROT-IDEM"));

            PedidoRepositorioJdbc repo2 = new PedidoRepositorioJdbc(c);
            List<Pedido> encontrados = repo2.buscarPorComprador("ana");
            assertEquals(1, encontrados.size());
            assertEquals("PROT-IDEM-ana", encontrados.get(0).getId());
        }
    }

    @Test
    public void deveRecuperarMultiplosPedidosDoMesmoCompradorOrdenadosPorIdSemMisturarItens() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);

            Pedido p2 = criarPedido("PROT-02-ana", "ana", "Mercado Dois", "PROT-02");
            Pedido p1 = criarPedido("PROT-01-ana", "ana", "Mercado Um", "PROT-01");
            Map<String, Integer> itensP1 = new LinkedHashMap<>();
            itensP1.put("CAF-0010", 4);
            Map<String, BigDecimal> valoresP1 = new LinkedHashMap<>();
            valoresP1.put("CAF-0010", new BigDecimal("36.00"));
            p1.setItens(itensP1);
            p1.setValoresPorSku(valoresP1);
            p1.setSubtotal(new BigDecimal("36.00"));
            p1.setFrete(new BigDecimal("4.00"));
            p1.setTotal(new BigDecimal("40.00"));

            repo.salvar(p2);
            repo.salvar(p1);

            List<Pedido> pedidos = repo.buscarPorComprador("ana");
            assertEquals(2, pedidos.size());
            assertEquals("PROT-01-ana", pedidos.get(0).getId());
            assertEquals("Mercado Um", pedidos.get(0).getMercado());
            assertEquals(1, pedidos.get(0).getItens().size());
            assertEquals(Integer.valueOf(4), pedidos.get(0).getItens().get("CAF-0010"));

            assertEquals("PROT-02-ana", pedidos.get(1).getId());
            assertEquals("Mercado Dois", pedidos.get(1).getMercado());
            assertEquals(2, pedidos.get(1).getItens().size());
            assertEquals(Integer.valueOf(2), pedidos.get(1).getItens().get("LEI-0001"));
        }
    }

    @Test
    public void devePreservarExcecaoOriginalQuandoRollbackOuRestauracaoAutoCommitTambemFalham() throws Exception {
        try (Connection real = abrirConexaoEmMemoria()) {
            Connection sabotada = (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class<?>[] { Connection.class },
                    (proxy, method, args) -> {
                        if ("rollback".equals(method.getName())) {
                            throw new SQLException("falha simulada no rollback");
                        }
                        if ("setAutoCommit".equals(method.getName()) && Boolean.TRUE.equals(args[0])) {
                            throw new SQLException("falha simulada ao restaurar autoCommit");
                        }
                        return invocar(real, method, args);
                    });

            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(sabotada);
            Pedido invalido = criarPedido("PROT-SUP-ana", "ana", "Mercado A", "PROT-SUP");
            invalido.getValoresPorSku().put("ARR-0002", null);

            PersistenciaException ex = assertThrows(PersistenciaException.class, () -> repo.salvar(invalido));

            assertNotNull(ex.getCause());
            assertEquals(2, ex.getSuppressed().length);
            assertTrue(ex.getSuppressed()[0] instanceof SQLException);
            assertTrue(ex.getSuppressed()[1] instanceof SQLException);
        }
    }

    @Test
    public void deveRetornarListaVaziaParaCompradorIdForaDoFormatoRn01SemConsultarNemAlterarBanco() throws Exception {
        try (Connection c = abrirConexaoEmMemoria()) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            repo.salvar(criarPedido("PROT-VAL-min", "a12", "Mercado A", "PROT-VAL"));
            String idLimite30 = "a123456789_.-0123456789abcdef0";
            repo.salvar(criarPedido("PROT-VAL-max", idLimite30, "Mercado A", "PROT-VAL"));

            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO pedido (id, comprador_id, mercado, protocolo, subtotal, frete, total) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, "PROT-LEG-invalido");
                ps.setString(2, "ANA_MAIUSCULA");
                ps.setString(3, "Mercado A");
                ps.setString(4, "PROT-LEG");
                ps.setBigDecimal(5, new BigDecimal("10.00"));
                ps.setBigDecimal(6, new BigDecimal("0.00"));
                ps.setBigDecimal(7, new BigDecimal("10.00"));
                ps.executeUpdate();
            }

            assertTrue(repo.buscarPorComprador("ANA_MAIUSCULA").isEmpty());
            assertTrue(repo.buscarPorComprador("ab").isEmpty());
            assertTrue(repo.buscarPorComprador(idLimite30 + "1").isEmpty());
            assertTrue(repo.buscarPorComprador("_ana").isEmpty());
            assertTrue(repo.buscarPorComprador(".ana").isEmpty());
            assertTrue(repo.buscarPorComprador("-ana").isEmpty());
            assertTrue(repo.buscarPorComprador("ana\n").isEmpty());
            assertTrue(repo.buscarPorComprador("ana silva").isEmpty());
            assertTrue(repo.buscarPorComprador("an\u00e1").isEmpty());
            assertTrue(repo.buscarPorComprador("a\u0661\u0662").isEmpty());
            assertTrue(repo.buscarPorComprador("").isEmpty());

            assertEquals(1, repo.buscarPorComprador("a12").size());
            assertEquals(1, repo.buscarPorComprador(idLimite30).size());
        }
    }

    private Connection criarConexaoMonitorada(Connection real, AtomicInteger conexoesFechadas,
                                              AtomicInteger recursosAbertos, AtomicInteger recursosFechados) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[] { Connection.class },
                (proxy, method, args) -> {
                    if ("close".equals(method.getName())) {
                        conexoesFechadas.incrementAndGet();
                    }
                    Object resultado = invocar(real, method, args);
                    if (resultado instanceof PreparedStatement ps) {
                        recursosAbertos.incrementAndGet();
                        return criarStatementMonitorado(ps, PreparedStatement.class, recursosAbertos, recursosFechados);
                    }
                    if (resultado instanceof Statement st) {
                        recursosAbertos.incrementAndGet();
                        return criarStatementMonitorado(st, Statement.class, recursosAbertos, recursosFechados);
                    }
                    return resultado;
                });
    }

    private Object criarStatementMonitorado(Object real, Class<?> iface,
                                            AtomicInteger recursosAbertos, AtomicInteger recursosFechados) {
        return Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[] { iface },
                (proxy, method, args) -> {
                    if ("close".equals(method.getName())) {
                        recursosFechados.incrementAndGet();
                    }
                    Object resultado = invocar(real, method, args);
                    if (resultado instanceof ResultSet rs) {
                        recursosAbertos.incrementAndGet();
                        return Proxy.newProxyInstance(
                                ResultSet.class.getClassLoader(),
                                new Class<?>[] { ResultSet.class },
                                (rsProxy, rsMethod, rsArgs) -> {
                                    if ("close".equals(rsMethod.getName())) {
                                        recursosFechados.incrementAndGet();
                                    }
                                    return invocar(rs, rsMethod, rsArgs);
                                });
                    }
                    return resultado;
                });
    }

    private Object invocar(Object alvo, java.lang.reflect.Method metodo, Object[] args) throws Throwable {
        try {
            return metodo.invoke(alvo, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}

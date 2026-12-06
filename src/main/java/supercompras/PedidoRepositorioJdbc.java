package supercompras;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Repositorio JDBC de pedidos com consultas parametrizadas, transacoes atomicas
 * e gerenciamento seguro de recursos sem fechar a conexao fornecida.
 */
public class PedidoRepositorioJdbc implements PedidoRepositorio {

    private static final String DDL_PEDIDO =
            "CREATE TABLE IF NOT EXISTS pedido ("
                    + "id VARCHAR(1000) PRIMARY KEY, "
                    + "comprador_id VARCHAR(200) NOT NULL, "
                    + "mercado VARCHAR(1000) NOT NULL, "
                    + "protocolo VARCHAR(1000) NOT NULL, "
                    + "subtotal DECIMAL(19,2) NOT NULL, "
                    + "frete DECIMAL(19,2) NOT NULL, "
                    + "total DECIMAL(19,2) NOT NULL)";

    private static final String DDL_PEDIDO_ITEM =
            "CREATE TABLE IF NOT EXISTS pedido_item ("
                    + "pedido_id VARCHAR(1000) NOT NULL, "
                    + "sku VARCHAR(50) NOT NULL, "
                    + "quantidade INT NOT NULL, "
                    + "valor DECIMAL(19,2) NOT NULL, "
                    + "PRIMARY KEY (pedido_id, sku), "
                    + "FOREIGN KEY (pedido_id) REFERENCES pedido(id))";

    private static final String SQL_INSERT_PEDIDO =
            "INSERT INTO pedido (id, comprador_id, mercado, protocolo, subtotal, frete, total) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";

    private static final String SQL_INSERT_ITEM =
            "INSERT INTO pedido_item (pedido_id, sku, quantidade, valor) VALUES (?, ?, ?, ?)";

    private static final String SQL_SELECT_PEDIDOS =
            "SELECT id, comprador_id, mercado, protocolo, subtotal, frete, total "
                    + "FROM pedido WHERE comprador_id = ? ORDER BY id";

    private static final String SQL_SELECT_ITENS =
            "SELECT sku, quantidade, valor FROM pedido_item WHERE pedido_id = ? ORDER BY sku";

    private static final Pattern COMPRADOR_ID_VALIDO = Pattern.compile("[a-z0-9][a-z0-9_.-]{2,29}");

    private final Connection conexao;

    public PedidoRepositorioJdbc(Connection c) {
        if (c == null) {
            throw new IllegalArgumentException("Conexao JDBC obrigatoria");
        }
        this.conexao = c;
        inicializarEsquema();
    }

    @Override
    public void salvar(Pedido pedido) {
        validarPedido(pedido);
        boolean autoCommitOriginal = lerAutoCommit(pedido.getId());
        boolean iniciouTransacao = false;
        Savepoint savepoint = null;
        Throwable falhaPrincipal = null;

        try {
            if (autoCommitOriginal) {
                conexao.setAutoCommit(false);
                iniciouTransacao = true;
            } else {
                savepoint = conexao.setSavepoint();
            }

            inserirPedidoEItens(pedido);
            finalizarTransacao(iniciouTransacao, savepoint);
        } catch (SQLException e) {
            PersistenciaException persistencia = new PersistenciaException(
                    "Falha ao salvar pedido " + pedido.getId(), e);
            falhaPrincipal = persistencia;
            reverterTransacao(iniciouTransacao, savepoint, persistencia);
            throw persistencia;
        } catch (RuntimeException | Error e) {
            falhaPrincipal = e;
            reverterTransacao(iniciouTransacao, savepoint, e);
            throw e;
        } finally {
            restaurarAutoCommitSeNecessario(iniciouTransacao, autoCommitOriginal, falhaPrincipal);
        }
    }

    @Override
    public List<Pedido> buscarPorComprador(String compradorId) {
        if (compradorId == null || !COMPRADOR_ID_VALIDO.matcher(compradorId).matches()) {
            return List.of();
        }
        assert conexao != null : "Conexao JDBC deve estar inicializada";
        List<Pedido> resultado = new ArrayList<>();
        try (PreparedStatement psPedido = conexao.prepareStatement(SQL_SELECT_PEDIDOS);
             PreparedStatement psItens = conexao.prepareStatement(SQL_SELECT_ITENS)) {
            psPedido.setString(1, compradorId);
            try (ResultSet rs = psPedido.executeQuery()) {
                while (rs.next()) {
                    resultado.add(mapearPedido(rs, psItens));
                }
            }
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao buscar pedidos do comprador", e);
        }
        return Collections.unmodifiableList(resultado);
    }

    private void inicializarEsquema() {
        try (Statement st = conexao.createStatement()) {
            st.execute(DDL_PEDIDO);
            st.execute(DDL_PEDIDO_ITEM);
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao inicializar esquema do repositorio JDBC", e);
        }
    }

    private static void validarPedido(Pedido pedido) {
        if (pedido == null) {
            throw new IllegalArgumentException("Pedido nao pode ser nulo");
        }
    }

    private boolean lerAutoCommit(String pedidoId) {
        try {
            return conexao.getAutoCommit();
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao consultar autoCommit ao salvar pedido " + pedidoId, e);
        }
    }

    private void inserirPedidoEItens(Pedido pedido) throws SQLException {
        assert conexao != null : "Conexao JDBC deve estar inicializada";
        try (PreparedStatement psPedido = conexao.prepareStatement(SQL_INSERT_PEDIDO);
             PreparedStatement psItem = conexao.prepareStatement(SQL_INSERT_ITEM)) {
            psPedido.setString(1, pedido.getId());
            psPedido.setString(2, pedido.getCompradorId());
            psPedido.setString(3, pedido.getMercado());
            psPedido.setString(4, pedido.getProtocolo());
            psPedido.setBigDecimal(5, pedido.getSubtotal());
            psPedido.setBigDecimal(6, pedido.getFrete());
            psPedido.setBigDecimal(7, pedido.getTotal());
            psPedido.executeUpdate();

            Map<String, Integer> itens = pedido.getItens();
            Map<String, BigDecimal> valores = pedido.getValoresPorSku();
            if (itens != null) {
                for (Map.Entry<String, Integer> entrada : itens.entrySet()) {
                    psItem.setString(1, pedido.getId());
                    psItem.setString(2, entrada.getKey());
                    psItem.setInt(3, entrada.getValue());
                    psItem.setBigDecimal(4, valores == null ? null : valores.get(entrada.getKey()));
                    psItem.executeUpdate();
                }
            }
        }
    }

    private void finalizarTransacao(boolean iniciouTransacao, Savepoint savepoint) throws SQLException {
        if (iniciouTransacao) {
            conexao.commit();
        } else if (savepoint != null) {
            conexao.releaseSavepoint(savepoint);
        }
    }

    private void reverterTransacao(boolean iniciouTransacao, Savepoint savepoint, Throwable falhaPrincipal) {
        try {
            if (iniciouTransacao) {
                conexao.rollback();
            } else if (savepoint != null) {
                conexao.rollback(savepoint);
            }
        } catch (SQLException exRollback) {
            falhaPrincipal.addSuppressed(exRollback);
        }
    }

    private void restaurarAutoCommitSeNecessario(boolean iniciouTransacao, boolean autoCommitOriginal,
                                                 Throwable falhaPrincipal) {
        if (!iniciouTransacao) {
            return;
        }
        try {
            conexao.setAutoCommit(autoCommitOriginal);
        } catch (SQLException exAutoCommit) {
            if (falhaPrincipal != null) {
                falhaPrincipal.addSuppressed(exAutoCommit);
            } else {
                throw new PersistenciaException("Falha ao restaurar autoCommit da conexao JDBC", exAutoCommit);
            }
        }
    }

    private Pedido mapearPedido(ResultSet rs, PreparedStatement psItens) throws SQLException {
        Pedido pedido = new Pedido();
        String pedidoId = rs.getString("id");
        pedido.setId(pedidoId);
        pedido.setCompradorId(rs.getString("comprador_id"));
        pedido.setMercado(rs.getString("mercado"));
        pedido.setProtocolo(rs.getString("protocolo"));
        pedido.setSubtotal(normalizarEscala(rs.getBigDecimal("subtotal")));
        pedido.setFrete(normalizarEscala(rs.getBigDecimal("frete")));
        pedido.setTotal(normalizarEscala(rs.getBigDecimal("total")));
        carregarItens(pedido, pedidoId, psItens);
        pedido.congelar();
        return pedido;
    }

    private void carregarItens(Pedido pedido, String pedidoId, PreparedStatement psItens) throws SQLException {
        Map<String, Integer> itens = new TreeMap<>();
        Map<String, BigDecimal> valores = new TreeMap<>();
        psItens.setString(1, pedidoId);
        try (ResultSet ri = psItens.executeQuery()) {
            while (ri.next()) {
                String sku = ri.getString("sku");
                itens.put(sku, ri.getInt("quantidade"));
                valores.put(sku, normalizarEscala(ri.getBigDecimal("valor")));
            }
        }
        pedido.setItens(Collections.unmodifiableMap(itens));
        pedido.setValoresPorSku(Collections.unmodifiableMap(valores));
    }

    private static BigDecimal normalizarEscala(BigDecimal valor) {
        return valor == null ? null : valor.setScale(2, RoundingMode.HALF_EVEN);
    }
}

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

public class PedidoRepositorioJdbc implements PedidoRepositorio {
    private final Connection conexao;

    public PedidoRepositorioJdbc(Connection c) {
        if (c == null) {
            throw new IllegalArgumentException("Conexao JDBC obrigatoria");
        }
        this.conexao = c;
        try (Statement s = conexao.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS pedido ("
                    + "id VARCHAR(1000) PRIMARY KEY, "
                    + "comprador_id VARCHAR(200) NOT NULL, "
                    + "mercado VARCHAR(1000) NOT NULL, "
                    + "protocolo VARCHAR(1000) NOT NULL, "
                    + "subtotal DECIMAL(19,2) NOT NULL, "
                    + "frete DECIMAL(19,2) NOT NULL, "
                    + "total DECIMAL(19,2) NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS pedido_item ("
                    + "pedido_id VARCHAR(1000) NOT NULL, "
                    + "sku VARCHAR(50) NOT NULL, "
                    + "quantidade INT NOT NULL, "
                    + "valor DECIMAL(19,2) NOT NULL, "
                    + "PRIMARY KEY (pedido_id, sku), "
                    + "FOREIGN KEY (pedido_id) REFERENCES pedido(id))");
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao inicializar esquema do repositorio JDBC", e);
        }
    }

    public void salvar(Pedido p) {
        if (p == null) {
            throw new IllegalArgumentException("Pedido nao pode ser nulo");
        }
        boolean autoCommitOriginal;
        try {
            autoCommitOriginal = conexao.getAutoCommit();
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao consultar autoCommit ao salvar pedido " + p.getId(), e);
        }

        boolean iniciouTransacao = false;
        Savepoint savepoint = null;
        Throwable falhaPrincipal = null;
        String sqlPedido = "INSERT INTO pedido (id, comprador_id, mercado, protocolo, subtotal, frete, total) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        String sqlItem = "INSERT INTO pedido_item (pedido_id, sku, quantidade, valor) VALUES (?, ?, ?, ?)";
        try {
            if (autoCommitOriginal) {
                conexao.setAutoCommit(false);
                iniciouTransacao = true;
            } else {
                savepoint = conexao.setSavepoint();
            }
            try (PreparedStatement psPedido = conexao.prepareStatement(sqlPedido);
                 PreparedStatement psItem = conexao.prepareStatement(sqlItem)) {
                psPedido.setString(1, p.getId());
                psPedido.setString(2, p.getCompradorId());
                psPedido.setString(3, p.getMercado());
                psPedido.setString(4, p.getProtocolo());
                psPedido.setBigDecimal(5, p.getSubtotal());
                psPedido.setBigDecimal(6, p.getFrete());
                psPedido.setBigDecimal(7, p.getTotal());
                psPedido.executeUpdate();

                for (Map.Entry<String, Integer> e : p.getItens().entrySet()) {
                    psItem.setString(1, p.getId());
                    psItem.setString(2, e.getKey());
                    psItem.setInt(3, e.getValue());
                    psItem.setBigDecimal(4, p.getValoresPorSku().get(e.getKey()));
                    psItem.executeUpdate();
                }
            }
            if (iniciouTransacao) {
                conexao.commit();
            } else if (savepoint != null) {
                conexao.releaseSavepoint(savepoint);
            }
        } catch (SQLException e) {
            PersistenciaException persistencia = new PersistenciaException("Falha ao salvar pedido " + p.getId(), e);
            falhaPrincipal = persistencia;
            reverter(iniciouTransacao, savepoint, persistencia);
            throw persistencia;
        } catch (RuntimeException | Error e) {
            falhaPrincipal = e;
            reverter(iniciouTransacao, savepoint, e);
            throw e;
        } finally {
            if (iniciouTransacao) {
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
        }
    }

    private void reverter(boolean iniciouTransacao, Savepoint savepoint, Throwable falhaPrincipal) {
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

    public List<Pedido> buscarPorComprador(String compradorId) {
        if (compradorId == null) {
            return List.of();
        }
        String sqlPedido = "SELECT id, comprador_id, mercado, protocolo, subtotal, frete, total "
                + "FROM pedido WHERE comprador_id = ? ORDER BY id";
        String sqlItens = "SELECT sku, quantidade, valor FROM pedido_item WHERE pedido_id = ? ORDER BY sku";
        List<Pedido> resultado = new ArrayList<>();
        try (PreparedStatement psPedido = conexao.prepareStatement(sqlPedido);
             PreparedStatement psItens = conexao.prepareStatement(sqlItens)) {
            psPedido.setString(1, compradorId);
            try (ResultSet rs = psPedido.executeQuery()) {
                while (rs.next()) {
                    Pedido p = new Pedido();
                    String pedidoId = rs.getString("id");
                    p.setId(pedidoId);
                    p.setCompradorId(rs.getString("comprador_id"));
                    p.setMercado(rs.getString("mercado"));
                    p.setProtocolo(rs.getString("protocolo"));
                    p.setSubtotal(normalizarEscala(rs.getBigDecimal("subtotal")));
                    p.setFrete(normalizarEscala(rs.getBigDecimal("frete")));
                    p.setTotal(normalizarEscala(rs.getBigDecimal("total")));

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
                    p.setItens(Collections.unmodifiableMap(itens));
                    p.setValoresPorSku(Collections.unmodifiableMap(valores));
                    resultado.add(p);
                }
            }
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao buscar pedidos do comprador", e);
        }
        return Collections.unmodifiableList(resultado);
    }

    private static BigDecimal normalizarEscala(BigDecimal valor) {
        return valor == null ? null : valor.setScale(2, RoundingMode.HALF_EVEN);
    }
}

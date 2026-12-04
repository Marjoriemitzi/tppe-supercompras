package supercompras;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PedidoRepositorioJdbc implements PedidoRepositorio {
    private final Connection conexao;

    public PedidoRepositorioJdbc(Connection c) {
        if (c == null) {
            throw new IllegalArgumentException("Conexao JDBC obrigatoria");
        }
        this.conexao = c;
        try {
            Statement s = conexao.createStatement();
            s.execute("CREATE TABLE IF NOT EXISTS pedido (id VARCHAR(200) PRIMARY KEY, comprador_id VARCHAR(100), "
                    + "mercado VARCHAR(200), protocolo VARCHAR(200), subtotal DECIMAL(19,2), frete DECIMAL(19,2), total DECIMAL(19,2))");
            s.execute("CREATE TABLE IF NOT EXISTS pedido_item (pedido_id VARCHAR(200), sku VARCHAR(20), "
                    + "quantidade INT, valor DECIMAL(19,2))");
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void salvar(Pedido p) {
        if (p == null) {
            throw new IllegalArgumentException("Pedido nao pode ser nulo");
        }
        String sqlPedido = "INSERT INTO pedido (id, comprador_id, mercado, protocolo, subtotal, frete, total) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        String sqlItem = "INSERT INTO pedido_item (pedido_id, sku, quantidade, valor) VALUES (?, ?, ?, ?)";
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
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao salvar pedido " + p.getId(), e);
        }
    }

    public List<Pedido> buscarPorComprador(String compradorId) {
        List<Pedido> r = new ArrayList<>();
        try {
            Statement s = conexao.createStatement();
            ResultSet rs = s.executeQuery("SELECT * FROM pedido WHERE comprador_id = '" + compradorId + "'");
            while (rs.next()) {
                Pedido p = new Pedido();
                p.setId(rs.getString("id"));
                p.setCompradorId(rs.getString("comprador_id"));
                p.setMercado(rs.getString("mercado"));
                p.setProtocolo(rs.getString("protocolo"));
                p.setSubtotal(rs.getBigDecimal("subtotal"));
                p.setFrete(rs.getBigDecimal("frete"));
                p.setTotal(rs.getBigDecimal("total"));
                Statement s2 = conexao.createStatement();
                ResultSet ri = s2.executeQuery("SELECT * FROM pedido_item WHERE pedido_id = '" + p.getId() + "'");
                while (ri.next()) {
                    p.getItens().put(ri.getString("sku"), ri.getInt("quantidade"));
                    p.getValoresPorSku().put(ri.getString("sku"), ri.getBigDecimal("valor"));
                }
                r.add(p);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return r;
    }
}

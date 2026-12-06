package supercompras;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ResultadoRodada {
    public String mercadoVencedor;
    public String protocolo;
    public BigDecimal totalLote;
    public List<Pedido> pedidos = new ArrayList<>();

    public String getMercadoVencedor() { return mercadoVencedor; }
    public String getProtocolo() { return protocolo; }
    public BigDecimal getTotalLote() {
        if (totalLote == null) {
            throw new IllegalStateException("Total da rodada nao definido");
        }
        return totalLote.setScale(2, RoundingMode.HALF_EVEN);
    }
    public List<Pedido> getPedidos() { return Collections.unmodifiableList(pedidos); }
}

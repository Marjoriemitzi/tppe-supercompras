package supercompras;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class Pedido {
    private String id;
    private String compradorId;
    private String mercado;
    private String protocolo;
    private Map<String, Integer> itens = new HashMap<>();
    private Map<String, BigDecimal> valoresPorSku = new HashMap<>();
    private BigDecimal subtotal;
    private BigDecimal frete;
    private BigDecimal total;
    private boolean congelado;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getCompradorId() { return compradorId; }
    public void setCompradorId(String compradorId) { this.compradorId = compradorId; }
    public String getMercado() { return mercado; }
    public void setMercado(String mercado) { this.mercado = mercado; }
    public String getProtocolo() { return protocolo; }
    public void setProtocolo(String protocolo) { this.protocolo = protocolo; }
    public Map<String, Integer> getItens() {
        return congelado ? Collections.unmodifiableMap(itens) : itens;
    }
    public void setItens(Map<String, Integer> itens) { this.itens = itens; }
    public Map<String, BigDecimal> getValoresPorSku() {
        return congelado ? Collections.unmodifiableMap(valoresPorSku) : valoresPorSku;
    }
    public void setValoresPorSku(Map<String, BigDecimal> v) {
        if (v == null) {
            throw new IllegalArgumentException("Valores por SKU obrigatorios");
        }
        Map<String, BigDecimal> normalizados = new HashMap<>();
        for (Map.Entry<String, BigDecimal> entrada : v.entrySet()) {
            if (entrada.getValue() == null) {
                throw new IllegalArgumentException("Valor por SKU nao pode ser nulo");
            }
            normalizados.put(entrada.getKey(), entrada.getValue().setScale(2, RoundingMode.HALF_EVEN));
        }
        this.valoresPorSku = normalizados;
    }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = normalizar(subtotal); }
    public BigDecimal getFrete() { return frete; }
    public void setFrete(BigDecimal frete) { this.frete = normalizar(frete); }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = normalizar(total); }
    public boolean isCongelado() { return congelado; }
    public void congelar() {
        itens = Collections.unmodifiableMap(new HashMap<>(itens));
        valoresPorSku = Collections.unmodifiableMap(new HashMap<>(valoresPorSku));
        congelado = true;
    }
    public void descongelar() { this.congelado = false; }

    private static BigDecimal normalizar(BigDecimal valor) {
        if (valor == null) {
            throw new IllegalArgumentException("Valor monetario nao pode ser nulo");
        }
        return valor.setScale(2, RoundingMode.HALF_EVEN);
    }
}

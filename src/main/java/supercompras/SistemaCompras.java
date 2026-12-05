package supercompras;

import java.math.BigDecimal;
import java.util.*;

/**
 * Compras coletivas de supermercado.
 * (código legado: funciona "na maioria dos casos")
 */
public class SistemaCompras {
    public List<Mercado> mercados;
    public PedidoRepositorio repo;
    public Map<String, Map<String, Integer>> listas = new LinkedHashMap<>();
    static int contador = 0;

    public SistemaCompras(List<Mercado> mercados, PedidoRepositorio repo) {
        this.mercados = mercados;
        this.repo = repo;
    }

    // recebe a lista de um comprador
    public void receberLista(String compradorId, Map<String, Integer> itens) {
        System.out.println("Recebendo lista de " + compradorId + " com itens " + itens);
        if (itens == null) {
            return;
        }
        listas.put(compradorId, itens);
    }

    // fecha a rodada: cota, compra e divide
    public ResultadoRodada fecharRodada() {
        contador++;
        Map<String, Integer> lote = LoteCompras.consolidar(listas);
        Mercado vencedor;
        SelecaoCotacao selecao = cotarESelecionarPorMenorSubtotal(lote);
        vencedor = selecao.vencedor();
        Map<String, BigDecimal> melhorPrecos = selecao.precos();
        // compra
        String protocolo = null;
        try {
            protocolo = vencedor.comprar(lote, melhorPrecos);
        } catch (Exception e) {
            e.printStackTrace();
        }
        ResultadoRodada r = new ResultadoRodada();
        r.mercadoVencedor = vencedor.nome();
        r.protocolo = protocolo;
        BigDecimal freteLote = null;
        try {
            freteLote = vencedor.frete(lote);
        } catch (Exception e) {
        }
        double totalLote = 0;
        // divide entre os compradores
        for (String c : listas.keySet()) {
            Map<String, Integer> l = listas.get(c);
            Pedido p = new Pedido();
            p.setId(protocolo + "-" + c);
            p.setCompradorId(c);
            p.setMercado(vencedor.nome());
            p.setProtocolo(protocolo);
            p.setItens(l);
            double sub = 0;
            Map<String, BigDecimal> valores = new HashMap<>();
            for (String sku : l.keySet()) {
                double v = melhorPrecos.get(sku).doubleValue() * l.get(sku);
                v = Math.round(v * 100) / 100.0;
                valores.put(sku, BigDecimal.valueOf(v));
                sub += v;
            }
            p.setValoresPorSku(valores);
            p.setSubtotal(BigDecimal.valueOf(sub));
            double f = freteLote.doubleValue() / listas.size();
            p.setFrete(BigDecimal.valueOf(Math.round(f * 100) / 100.0));
            p.setTotal(BigDecimal.valueOf(Math.round((sub + f) * 100) / 100.0));
            totalLote += sub + f;
            r.pedidos.add(p);
            repo.salvar(p);
        }
        r.totalLote = BigDecimal.valueOf(Math.round(totalLote * 100) / 100.0);
        listas.clear();
        return r;
    }

    private SelecaoCotacao cotarESelecionarPorMenorSubtotal(Map<String, Integer> lote) {
        Mercado vencedor = null;
        double menorSubtotal = 999999999;
        Map<String, BigDecimal> melhorPrecos = null;
        for (Mercado mercado : mercados) {
            double subtotal = 0;
            Map<String, BigDecimal> precosCotados = null;
            try {
                precosCotados = mercado.cotarPrecosUnitarios(lote);
                for (String sku : lote.keySet()) {
                    BigDecimal precoUnitario = precosCotados.get(sku);
                    if (precoUnitario == null) {
                        subtotal += 0;
                    } else {
                        subtotal += precoUnitario.doubleValue() * lote.get(sku);
                    }
                }
                // frete a gente soma depois
            } catch (MercadoIndisponivelException | RuntimeException e) {
                System.out.println("erro no mercado " + mercado.nome());
                continue;
            }
            if (subtotal < menorSubtotal) {
                menorSubtotal = subtotal;
                vencedor = mercado;
                melhorPrecos = precosCotados;
            }
        }
        return new SelecaoCotacao(vencedor, melhorPrecos);
    }

    private record SelecaoCotacao(Mercado vencedor, Map<String, BigDecimal> precos) {
    }
}

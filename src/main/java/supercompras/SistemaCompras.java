package supercompras;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Fachada para orquestracao das rodadas de compras coletivas.
 */
public class SistemaCompras {
    private final List<Mercado> mercados;
    private final PedidoRepositorio repo;
    final Map<String, Map<String, Integer>> listas = new LinkedHashMap<>();

    public SistemaCompras(List<Mercado> mercados, PedidoRepositorio repo) {
        this.mercados = mercados;
        this.repo = repo;
    }

    public void receberLista(String compradorId, Map<String, Integer> itens) {
        System.out.println("Recebendo lista de " + compradorId + " com itens " + itens);
        if (itens == null) {
            return;
        }
        listas.put(compradorId, itens);
    }

    public ResultadoRodada fecharRodada() {
        if (listas.isEmpty()) {
            throw new IllegalStateException("Nao ha listas pendentes para fechar a rodada");
        }
        Map<String, Integer> lote = consolidarLote(listas);
        CotacaoSelecionada cotacao = selecionarCotacao(lote);
        String protocolo = confirmarCompra(cotacao, lote);

        Map<String, Map<String, Integer>> listasDaRodada = new LinkedHashMap<>(listas);
        listas.clear();

        ResultadoRodada resultado = montarResultado(cotacao, protocolo, listasDaRodada);
        RuntimeException primeiraFalha = null;
        int totalFalhas = 0;
        for (Pedido pedido : resultado.getPedidos()) {
            try {
                repo.salvar(pedido);
            } catch (RuntimeException e) {
                totalFalhas++;
                if (primeiraFalha == null) {
                    primeiraFalha = e;
                }
            }
        }
        if (primeiraFalha != null) {
            throw new PersistenciaException(
                    "Falha ao salvar " + totalFalhas + " de " + resultado.getPedidos().size()
                            + " pedido(s) da compra confirmada (protocolo=" + protocolo
                            + ", mercado=" + cotacao.nomeMercado() + ")",
                    primeiraFalha);
        }
        return resultado;
    }

    private Map<String, Integer> consolidarLote(Map<String, Map<String, Integer>> listasPendentes) {
        Map<String, Integer> lote = new TreeMap<>();
        for (Map<String, Integer> itens : listasPendentes.values()) {
            for (Map.Entry<String, Integer> entrada : itens.entrySet()) {
                lote.merge(entrada.getKey(), entrada.getValue(), Integer::sum);
            }
        }
        return lote;
    }

    private CotacaoSelecionada selecionarCotacao(Map<String, Integer> lote) {
        Mercado vencedor = null;
        double melhorTotal = 999999999;
        Map<String, BigDecimal> melhorPrecos = null;
        for (Mercado m : mercados) {
            double total = 0;
            Map<String, BigDecimal> precos;
            try {
                precos = m.cotarPrecosUnitarios(lote);
                for (String sku : lote.keySet()) {
                    BigDecimal p = precos.get(sku);
                    if (p != null) {
                        total += p.doubleValue() * lote.get(sku);
                    }
                }
            } catch (Throwable t) {
                System.out.println("erro no mercado " + m.nome());
                continue;
            }
            if (total < melhorTotal) {
                melhorTotal = total;
                vencedor = m;
                melhorPrecos = precos;
            }
        }
        if (vencedor == null) {
            throw new SemCotacaoValidaException("Nenhum mercado apresentou cotacao valida para a rodada");
        }
        BigDecimal freteLote;
        try {
            freteLote = vencedor.frete(lote);
        } catch (MercadoIndisponivelException | RuntimeException e) {
            throw new SemCotacaoValidaException("Falha ao consultar frete do mercado selecionado");
        }
        if (freteLote == null) {
            throw new SemCotacaoValidaException("Frete invalido retornado pelo mercado selecionado");
        }
        return new CotacaoSelecionada(vencedor, vencedor.nome(), melhorPrecos, freteLote);
    }

    private String confirmarCompra(CotacaoSelecionada cotacao, Map<String, Integer> lote) {
        String protocolo;
        try {
            protocolo = cotacao.mercado().comprar(lote, cotacao.precos());
        } catch (MercadoIndisponivelException | RuntimeException e) {
            throw new CompraNaoRealizadaException("Nenhum mercado com cotacao valida aceitou a compra");
        }
        if (protocolo == null || protocolo.isBlank()) {
            throw new CompraNaoRealizadaException("Mercado retornou protocolo invalido ao confirmar compra");
        }
        return protocolo;
    }

    private ResultadoRodada montarResultado(CotacaoSelecionada cotacao, String protocolo,
                                            Map<String, Map<String, Integer>> listasDaRodada) {
        ResultadoRodada resultado = new ResultadoRodada();
        resultado.mercadoVencedor = cotacao.nomeMercado();
        resultado.protocolo = protocolo;
        double totalLote = 0;

        for (Map.Entry<String, Map<String, Integer>> entrada : listasDaRodada.entrySet()) {
            String comprador = entrada.getKey();
            Map<String, Integer> itens = entrada.getValue();
            Pedido p = new Pedido();
            p.setId(protocolo + "-" + comprador);
            p.setCompradorId(comprador);
            p.setMercado(cotacao.nomeMercado());
            p.setProtocolo(protocolo);
            p.setItens(itens);
            double sub = 0;
            Map<String, BigDecimal> valores = new HashMap<>();
            for (String sku : itens.keySet()) {
                double v = cotacao.precos().get(sku).doubleValue() * itens.get(sku);
                v = Math.round(v * 100) / 100.0;
                valores.put(sku, BigDecimal.valueOf(v));
                sub += v;
            }
            p.setValoresPorSku(valores);
            p.setSubtotal(BigDecimal.valueOf(sub));
            double f = cotacao.frete().doubleValue() / listasDaRodada.size();
            p.setFrete(BigDecimal.valueOf(Math.round(f * 100) / 100.0));
            p.setTotal(BigDecimal.valueOf(Math.round((sub + f) * 100) / 100.0));
            totalLote += sub + f;
            resultado.pedidos.add(p);
        }
        resultado.totalLote = BigDecimal.valueOf(Math.round(totalLote * 100) / 100.0);
        return resultado;
    }

    private record CotacaoSelecionada(Mercado mercado, String nomeMercado,
                                      Map<String, BigDecimal> precos, BigDecimal frete) {
    }
}

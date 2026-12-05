package supercompras;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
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
        if (mercados == null) {
            throw new IllegalArgumentException("Lista de mercados obrigatoria");
        }
        if (repo == null) {
            throw new IllegalArgumentException("Repositorio de pedidos obrigatorio");
        }
        this.mercados = Collections.unmodifiableList(new ArrayList<>(mercados));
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
        Map<String, Map<String, Integer>> listasDaRodada = consumirListasPendentes();

        ResultadoRodada resultado = montarResultado(cotacao, protocolo, listasDaRodada);
        PersistenciaRodada.salvarTodos(repo, resultado.getPedidos(), protocolo, cotacao.nomeMercado());
        return resultado;
    }

    private Map<String, Map<String, Integer>> consumirListasPendentes() {
        assert !listas.isEmpty() : "Listas pendentes nao podem estar vazias apos compra confirmada";
        Map<String, Map<String, Integer>> snapshot = new LinkedHashMap<>(listas);
        listas.clear();
        return snapshot;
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
            if (m == null) {
                continue;
            }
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
            } catch (MercadoIndisponivelException | RuntimeException t) {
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
        assert protocolo != null && !protocolo.isBlank() : "Protocolo confirmado obrigatorio";
        assert !listasDaRodada.isEmpty() : "Rodada deve conter ao menos um comprador";

        ResultadoRodada resultado = new ResultadoRodada();
        resultado.mercadoVencedor = cotacao.nomeMercado();
        resultado.protocolo = protocolo;
        double freteUnitario = cotacao.frete().doubleValue() / listasDaRodada.size();
        double totalLote = 0;

        for (Map.Entry<String, Map<String, Integer>> entrada : listasDaRodada.entrySet()) {
            Pedido pedido = criarPedido(cotacao, protocolo, entrada.getKey(), entrada.getValue(), freteUnitario);
            totalLote += pedido.getSubtotal().doubleValue() + freteUnitario;
            resultado.pedidos.add(pedido);
        }
        resultado.totalLote = BigDecimal.valueOf(Math.round(totalLote * 100) / 100.0);
        return resultado;
    }

    private Pedido criarPedido(CotacaoSelecionada cotacao, String protocolo, String comprador,
                               Map<String, Integer> itens, double freteUnitario) {
        Pedido pedido = new Pedido();
        pedido.setId(protocolo + "-" + comprador);
        pedido.setCompradorId(comprador);
        pedido.setMercado(cotacao.nomeMercado());
        pedido.setProtocolo(protocolo);
        pedido.setItens(itens);

        double subtotal = 0;
        Map<String, BigDecimal> valores = new HashMap<>();
        for (String sku : itens.keySet()) {
            double valor = Math.round(cotacao.precos().get(sku).doubleValue() * itens.get(sku) * 100) / 100.0;
            valores.put(sku, BigDecimal.valueOf(valor));
            subtotal += valor;
        }
        pedido.setValoresPorSku(valores);
        pedido.setSubtotal(BigDecimal.valueOf(subtotal));
        pedido.setFrete(BigDecimal.valueOf(Math.round(freteUnitario * 100) / 100.0));
        pedido.setTotal(BigDecimal.valueOf(Math.round((subtotal + freteUnitario) * 100) / 100.0));
        return pedido;
    }

    private record CotacaoSelecionada(Mercado mercado, String nomeMercado,
                                      Map<String, BigDecimal> precos, BigDecimal frete) {
    }
}

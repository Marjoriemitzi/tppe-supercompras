package supercompras;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Logger;
import java.math.RoundingMode;

/** Fachada para orquestracao das rodadas de compras coletivas
 */
public class SistemaCompras {
    private static final Logger LOGGER = Logger.getLogger(SistemaCompras.class.getName());
    private static final BigDecimal PRECO_MINIMO = new BigDecimal("0.01");

    private final List<Mercado> mercados;
    private final PedidoRepositorio repo;
    final Map<String, Map<String, Integer>> listas = new LinkedHashMap<>();
    private final ServicoCompra servicoCompra = new ServicoCompra();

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
        ValidadorEntrada.validarCompradorId(compradorId);
        if (listas.containsKey(compradorId)) {
            String msg = "Lista de compras rejeitada: comprador ja enviou lista nesta rodada.";
            LogSeguro.aviso(msg);
            throw new EntradaInvalidaException(msg);
        }
        Map<String, Integer> copiaSegura = ValidadorEntrada.validarECopiarLista(itens);
        listas.put(compradorId, copiaSegura);
    }

    public ResultadoRodada fecharRodada() {
        if (listas.isEmpty()) {
            throw new IllegalStateException("Nao ha listas pendentes para fechar a rodada");
        }
        Map<String, Integer> lote = LoteCompras.consolidar(listas);
        List<CotacaoValida> cotacoes = ordenarPorMenorTotal(lote, coletarCotacoes(lote));
        ServicoCompra.CompraRealizada compra = servicoCompra.comprar(lote, comoCandidatos(cotacoes));
        CotacaoSelecionada cotacao = cotacaoDaCompra(compra, cotacoes);
        String protocolo = compra.protocolo();
        Map<String, Map<String, Integer>> listasDaRodada = consumirListasPendentes();

        ResultadoRodada resultado = montarResultado(cotacao, protocolo, listasDaRodada);
        PersistenciaRodada.salvarTodos(repo, resultado.getPedidos(), protocolo, cotacao.nomeMercado());
        return resultado;
    }

    private Map<String, Map<String, Integer>> consumirListasPendentes() {
        assert !listas.isEmpty() : "Listas pendentes nao podem estar vazias apos compra confirmada";
        Map<String, Map<String, Integer>> snapshot = new TreeMap<>(listas);
        listas.clear();
        return snapshot;
    }

    private static List<ServicoCompra.Candidato> comoCandidatos(List<CotacaoValida> cotacoes) {
        List<ServicoCompra.Candidato> candidatos = new ArrayList<>();
        for (CotacaoValida cotacao : cotacoes) {
            candidatos.add(new ServicoCompra.Candidato(cotacao.mercado(), cotacao.precos()));
        }
        return candidatos;
    }

    private static CotacaoSelecionada cotacaoDaCompra(ServicoCompra.CompraRealizada compra,
                                                      List<CotacaoValida> cotacoes) {
        for (CotacaoValida cotacao : cotacoes) {
            if (cotacao.mercado() == compra.mercado()) {
                return new CotacaoSelecionada(cotacao.mercado(), cotacao.nome(), compra.precos(), cotacao.frete());
            }
        }
        throw new AssertionError("Mercado da compra deve estar entre as cotacoes validas");
    }

    private ResultadoRodada montarResultado(CotacaoSelecionada cotacao, String protocolo,
                                            Map<String, Map<String, Integer>> listasDaRodada) {
        assert protocolo != null && !protocolo.isBlank() : "Protocolo confirmado obrigatorio";
        assert !listasDaRodada.isEmpty() : "Rodada deve conter ao menos um comprador";

        ResultadoRodada resultado = new ResultadoRodada();
        resultado.mercadoVencedor = cotacao.nomeMercado();
        resultado.protocolo = protocolo;
        double freteUnitario = cotacao.frete().doubleValue() / listasDaRodada.size();

        for (Map.Entry<String, Map<String, Integer>> entrada : listasDaRodada.entrySet()) {
            Pedido pedido = criarPedido(cotacao, protocolo, entrada.getKey(), entrada.getValue(), freteUnitario);
            resultado.pedidos.add(pedido);
        }
        resultado.totalLote = totalDoMercado(cotacao, listasDaRodada);
        return resultado;
    }

    private static BigDecimal totalDoMercado(CotacaoSelecionada cotacao,
                                             Map<String, Map<String, Integer>> listas) {
        Map<String, Integer> lote = new HashMap<>();
        for (Map<String, Integer> itens : listas.values()) {
            for (Map.Entry<String, Integer> item : itens.entrySet()) {
                lote.merge(item.getKey(), item.getValue(), Integer::sum);
            }
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, Integer> item : lote.entrySet()) {
            BigDecimal linha = cotacao.precos().get(item.getKey())
                    .multiply(BigDecimal.valueOf(item.getValue()))
                    .setScale(2, RoundingMode.HALF_EVEN);
            total = total.add(linha);
        }
        return total.add(cotacao.frete().setScale(2, RoundingMode.HALF_EVEN));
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

    private List<CotacaoValida> coletarCotacoes(Map<String, Integer> lote) {
        List<CotacaoValida> cotacoes = new ArrayList<>();
        for (Mercado mercado : mercados) {
            CotacaoValida cotacao = coletarCotacao(mercado, lote);
            if (cotacao == null) {
                registrarDesqualificacao();
            } else {
                cotacoes.add(cotacao);
            }
        }
        return cotacoes;
    }

    private static CotacaoValida coletarCotacao(Mercado mercado, Map<String, Integer> lote) {
        try {
            String nome = mercado.nome();
            if (nome == null || nome.isBlank()) {
                return null;
            }
            Map<String, BigDecimal> precosExternos = mercado.cotarPrecosUnitarios(lote);
            if (precosExternos == null) {
                return null;
            }
            Map<String, BigDecimal> precosCapturados = new LinkedHashMap<>();
            for (String sku : lote.keySet()) {
                BigDecimal precoUnitario = precosExternos.get(sku);
                if (precoUnitario == null || precoUnitario.compareTo(PRECO_MINIMO) < 0) {
                    return null;
                }
                precosCapturados.put(sku, precoUnitario);
            }
            Map<String, BigDecimal> precosProtegidos = Collections.unmodifiableMap(precosCapturados);
            BigDecimal frete = mercado.frete(lote);
            if (frete == null || frete.signum() < 0) {
                return null;
            }
            return new CotacaoValida(mercado, nome, precosProtegidos, frete);
        } catch (MercadoIndisponivelException | RuntimeException e) {
            return null;
        }
    }

private static List<CotacaoValida> ordenarPorMenorTotal(Map<String, Integer> lote,
                                                        List<CotacaoValida> cotacoes) {
    List<CotacaoValida> ordenadas = new ArrayList<>(cotacoes);
    ordenadas.sort(Comparator.comparingDouble(cotacao -> total(lote, cotacao)));
    return ordenadas;
}

private static double total(Map<String, Integer> lote, CotacaoValida cotacao) {
    double total = 0;
    for (Map.Entry<String, BigDecimal> item : cotacao.precos().entrySet()) {
        total += item.getValue().doubleValue() * lote.get(item.getKey());
    }
    return total + cotacao.frete().doubleValue();
}

    private static void registrarDesqualificacao() {
        LOGGER.warning("Cotacao desqualificada");
    }

    private record CotacaoValida(Mercado mercado, String nome, Map<String, BigDecimal> precos, BigDecimal frete) {
    }
}
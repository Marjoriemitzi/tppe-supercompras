package supercompras;

import java.math.BigDecimal;
import java.util.*;
import java.util.logging.Logger;

/**
 * Compras coletivas de supermercado.
 * (código legado: funciona "na maioria dos casos")
 */
public class SistemaCompras {
    private static final Logger LOGGER = Logger.getLogger(SistemaCompras.class.getName());
    private static final BigDecimal PRECO_MINIMO = new BigDecimal("0.01");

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
        ValidadorEntrada.validarCompradorId(compradorId);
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
        List<CotacaoValida> cotacoes = coletarCotacoes(lote);
        CotacaoValida selecao = Objects.requireNonNull(selecionarPorMenorSubtotal(lote, cotacoes));
        Map<String, BigDecimal> precosCapturados = selecao.precos();
        BigDecimal freteLote = selecao.frete();
        // compra
        String protocolo = null;
        try {
            protocolo = selecao.mercado().comprar(lote, precosCapturados);
        } catch (Exception e) {
            e.printStackTrace();
        }
        ResultadoRodada r = new ResultadoRodada();
        r.mercadoVencedor = selecao.nome();
        r.protocolo = protocolo;
        double totalLote = 0;
        // divide entre os compradores
        for (String c : listas.keySet()) {
            Map<String, Integer> l = listas.get(c);
            Pedido p = new Pedido();
            p.setId(protocolo + "-" + c);
            p.setCompradorId(c);
            p.setMercado(selecao.nome());
            p.setProtocolo(protocolo);
            p.setItens(l);
            double sub = 0;
            Map<String, BigDecimal> valores = new HashMap<>();
            for (String sku : l.keySet()) {
                double v = precosCapturados.get(sku).doubleValue() * l.get(sku);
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

    private static CotacaoValida selecionarPorMenorSubtotal(Map<String, Integer> lote,
                                                            List<CotacaoValida> cotacoes) {
        CotacaoValida vencedora = null;
        double menorSubtotal = 999999999;
        for (CotacaoValida cotacao : cotacoes) {
            double subtotal = 0;
            for (Map.Entry<String, BigDecimal> item : cotacao.precos().entrySet()) {
                subtotal += item.getValue().doubleValue() * lote.get(item.getKey());
            }
            if (subtotal < menorSubtotal) {
                menorSubtotal = subtotal;
                vencedora = cotacao;
            }
        }
        return vencedora;
    }

    private static void registrarDesqualificacao() {
        LOGGER.warning("Cotacao desqualificada");
    }

    private record CotacaoValida(Mercado mercado, String nome, Map<String, BigDecimal> precos, BigDecimal frete) {
    }
}

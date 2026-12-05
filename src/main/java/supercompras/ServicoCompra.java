package supercompras;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.logging.Logger;

/** compra do lote com fail-over entre as cotações validas (RN-08) */
final class ServicoCompra {

    private static final Logger LOG = Logger.getLogger(ServicoCompra.class.getName());

    /** mercado com cotação valida e os preços unitarios que ele cotou */
    record Candidato(Mercado mercado, Map<String, BigDecimal> precos) {
    }

    /** mercado, protocolo devolvido e preços usados na compra */
    record CompraRealizada(Mercado mercado, String protocolo, Map<String, BigDecimal> precos) {
    }

    CompraRealizada comprar(Map<String, Integer> lote, List<Candidato> candidatosEmOrdem) {
        if (candidatosEmOrdem.isEmpty()) {
            throw new SemCotacaoValidaException("Nenhum mercado apresentou cotacao valida");
        }
        Map<String, Integer> loteImutavel = Collections.unmodifiableMap(new TreeMap<>(lote));
        Set<Mercado> jaTentados = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Candidato candidato : candidatosEmOrdem) {
            Mercado mercado = candidato.mercado();
            if (!jaTentados.add(mercado)) {
                continue;
            }
            Map<String, BigDecimal> precosDoLote = somenteSkusDoLote(candidato.precos(), loteImutavel);
            String protocolo = tentarComprar(mercado, loteImutavel, precosDoLote);
            if (protocolo != null && !protocolo.isBlank()) {
                return new CompraRealizada(mercado, protocolo, precosDoLote);
            }
            LOG.warning("Mercado nao confirmou a compra, tentando o proximo da lista");
        }
        throw new CompraNaoRealizadaException("Nenhum mercado com cotacao valida aceitou a compra");
    }

    private static Map<String, BigDecimal> somenteSkusDoLote(Map<String, BigDecimal> precos,
                                                            Map<String, Integer> lote) {
        Map<String, BigDecimal> filtrados = new TreeMap<>();
        for (String sku : lote.keySet()) {
            filtrados.put(sku, precos.get(sku));
        }
        return Collections.unmodifiableMap(filtrados);
    }

    /** Devolve o protocolo ou null se o mercado falhou, error naao é capturado */
    private static String tentarComprar(Mercado mercado, Map<String, Integer> lote,
                                        Map<String, BigDecimal> precos) {
        try {
            return mercado.comprar(lote, precos);
        } catch (MercadoIndisponivelException | RuntimeException e) {
            return null;
        }
    }
}
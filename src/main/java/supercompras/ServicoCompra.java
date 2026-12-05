package supercompras;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Compra do lote com fail-over entre as cotações válidas (RN-08).
 */
final class ServicoCompra {

    /** Mercado com cotação válida e os preços unitários que ele cotou. */
    record Candidato(Mercado mercado, Map<String, BigDecimal> precos) {
    }

    /** Compra aceita: mercado, protocolo devolvido e preços usados na compra. */
    record CompraRealizada(Mercado mercado, String protocolo, Map<String, BigDecimal> precos) {
    }

    CompraRealizada comprar(Map<String, Integer> lote, List<Candidato> candidatosEmOrdem) {
        throw new UnsupportedOperationException("RN-08 ainda nao implementada");
    }
}
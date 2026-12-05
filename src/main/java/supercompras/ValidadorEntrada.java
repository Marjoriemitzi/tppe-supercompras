package supercompras;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Barricada de validacao de entradas externas do sistema.
 */
final class ValidadorEntrada {

    private static final Pattern PADRAO_COMPRADOR_ID =
            Pattern.compile("^[a-z0-9][a-z0-9_.-]{2,29}$");

    private ValidadorEntrada() {
    }

    static void validarCompradorId(String compradorId) {
        if (compradorId == null || !PADRAO_COMPRADOR_ID.matcher(compradorId).matches()) {
            throw new EntradaInvalidaException("Identificador de comprador invalido.");
        }
    }

    static Map<String, Integer> validarECopiarLista(Map<String, Integer> itens) {
        // ainda nao implementado (TDD vermelho)
        return itens;
    }
}
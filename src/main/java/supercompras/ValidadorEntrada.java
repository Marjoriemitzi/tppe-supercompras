package supercompras;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Barricada de validacao de entradas externas do sistema (RN-01 e RN-02).
 */
final class ValidadorEntrada {

    private static final int MIN_ITENS = 1;
    private static final int MAX_ITENS = 20;
    private static final int MIN_QUANTIDADE = 1;
    private static final int MAX_QUANTIDADE = 999;

    private static final Pattern PADRAO_COMPRADOR_ID =
            Pattern.compile("^[a-z0-9][a-z0-9_.-]{2,29}$");
    private static final Pattern PADRAO_SKU =
            Pattern.compile("^[A-Z]{3}-[0-9]{4}$");

    private ValidadorEntrada() {
    }

    static void validarCompradorId(String compradorId) {
        if (compradorId == null || !PADRAO_COMPRADOR_ID.matcher(compradorId).matches()) {
            throw new EntradaInvalidaException("Identificador de comprador invalido.");
        }
    }

    static Map<String, Integer> validarECopiarLista(Map<String, Integer> itens) {
        if (itens == null) {
            rejeitar("Lista de compras rejeitada: mapa nulo.");
        }

        Map<String, Integer> copia = new LinkedHashMap<>();
        try {
            for (Map.Entry<String, Integer> entrada : itens.entrySet()) {
                if (entrada == null) {
                    rejeitar("Lista de compras rejeitada: entrada nula.");
                }
                if (copia.size() >= MAX_ITENS) {
                    rejeitar("Lista de compras rejeitada: quantidade de itens excede o limite permitido.");
                }

                String sku = entrada.getKey();
                Integer quantidade = entrada.getValue();

                if (sku == null || !PADRAO_SKU.matcher(sku).matches()) {
                    rejeitar("Lista de compras rejeitada: SKU em formato invalido.");
                }
                if (quantidade == null || quantidade < MIN_QUANTIDADE || quantidade > MAX_QUANTIDADE) {
                    rejeitar("Lista de compras rejeitada: quantidade fora do intervalo permitido.");
                }
                if (copia.containsKey(sku)) {
                    rejeitar("Lista de compras rejeitada: SKU duplicado na mesma lista.");
                }

                copia.put(sku, quantidade);
            }
        } catch (EntradaInvalidaException e) {
            throw e;
        } catch (RuntimeException e) {
            rejeitar("Lista de compras rejeitada: erro ao ler o mapa fornecido.");
        }

        if (copia.size() < MIN_ITENS) {
            rejeitar("Lista de compras rejeitada: lista vazia.");
        }

        return Collections.unmodifiableMap(copia);
    }

    private static void rejeitar(String mensagemGenerica) {
        LogSeguro.aviso(mensagemGenerica);
        throw new EntradaInvalidaException(mensagemGenerica);
    }
}
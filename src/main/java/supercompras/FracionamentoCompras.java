package supercompras;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class FracionamentoCompras {

    private static final RoundingMode ARREDONDAMENTO = RoundingMode.HALF_EVEN;

    private FracionamentoCompras() {
    }

    static Resultado fracionar(Map<String, Integer> lote,
                               Map<String, BigDecimal> precos,
                               BigDecimal frete,
                               Map<String, Map<String, Integer>> listasDaRodada,
                               String mercado,
                               String protocolo) {
        List<String> compradores = new ArrayList<>(listasDaRodada.keySet());
        Collections.sort(compradores);

        Map<String, Map<String, BigDecimal>> valoresPorComprador = new TreeMap<>();
        Map<String, Long> subtotalCentavos = new TreeMap<>();
        for (String comprador : compradores) {
            valoresPorComprador.put(comprador, new LinkedHashMap<>());
            subtotalCentavos.put(comprador, 0L);
        }

        long totalLinhaCentavos = 0L;
        for (String sku : lote.keySet()) {
            BigDecimal linha = arredondar(precos.get(sku).multiply(BigDecimal.valueOf(lote.get(sku))));
            long totalCentavos = emCentavos(linha);
            totalLinhaCentavos += totalCentavos;

            Map<String, Long> pesos = new TreeMap<>();
            long somaPesos = 0L;
            for (String comprador : compradores) {
                Integer quantidade = listasDaRodada.get(comprador).get(sku);
                long peso = quantidade == null ? 0L : quantidade.longValue();
                pesos.put(comprador, peso);
                somaPesos += peso;
            }

            Map<String, Long> parcelas = repartir(totalCentavos, pesos, somaPesos);
            for (String comprador : compradores) {
                long parcela = parcelas.get(comprador);
                BigDecimal valor = deCentavos(parcela);
                valoresPorComprador.get(comprador).put(sku, valor);
                subtotalCentavos.put(comprador, subtotalCentavos.get(comprador) + parcela);
            }
        }

        long freteCentavos = emCentavos(arredondar(frete));
        Map<String, Long> pesosFrete = new TreeMap<>();
        long somaSubtotais = 0L;
        for (String comprador : compradores) {
            long peso = subtotalCentavos.get(comprador);
            pesosFrete.put(comprador, peso);
            somaSubtotais += peso;
        }
        Map<String, Long> parcelasFrete = repartir(freteCentavos, pesosFrete, somaSubtotais);

        List<Pedido> pedidos = montarPedidos(compradores, listasDaRodada, valoresPorComprador,
                subtotalCentavos, parcelasFrete, mercado, protocolo);

        long totalLoteCentavos = totalLinhaCentavos + freteCentavos;
        return new Resultado(pedidos, deCentavos(totalLoteCentavos));
    }

    private static List<Pedido> montarPedidos(List<String> compradores,
                                               Map<String, Map<String, Integer>> listasDaRodada,
                                               Map<String, Map<String, BigDecimal>> valoresPorComprador,
                                               Map<String, Long> subtotalCentavos,
                                               Map<String, Long> parcelasFrete,
                                               String mercado,
                                               String protocolo) {
        List<Pedido> pedidos = new ArrayList<>();
        for (String comprador : compradores) {
            Pedido pedido = new Pedido();
            pedido.setId(protocolo + "-" + comprador);
            pedido.setCompradorId(comprador);
            pedido.setMercado(mercado);
            pedido.setProtocolo(protocolo);

            Map<String, Integer> itens = new LinkedHashMap<>(listasDaRodada.get(comprador));
            pedido.setItens(Collections.unmodifiableMap(itens));

            Map<String, BigDecimal> valores = new LinkedHashMap<>();
            for (Map.Entry<String, BigDecimal> entrada : valoresPorComprador.get(comprador).entrySet()) {
                valores.put(entrada.getKey(), entrada.getValue().setScale(2, ARREDONDAMENTO));
            }
            pedido.setValoresPorSku(Collections.unmodifiableMap(valores));

            long subtotal = subtotalCentavos.get(comprador);
            long freteComprador = parcelasFrete.get(comprador);
            pedido.setSubtotal(deCentavos(subtotal));
            pedido.setFrete(deCentavos(freteComprador));
            pedido.setTotal(deCentavos(subtotal + freteComprador));
            pedidos.add(pedido);
        }
        return Collections.unmodifiableList(pedidos);
    }

    private static Map<String, Long> repartir(long total, Map<String, Long> pesos, long somaPesos) {
        Map<String, Long> partes = new TreeMap<>();
        Map<String, Long> restos = new TreeMap<>();
        long somaPartesInteiras = 0L;

        for (Map.Entry<String, Long> entrada : pesos.entrySet()) {
            long peso = entrada.getValue();
            long parte;
            long resto;
            if (somaPesos == 0L) {
                parte = 0L;
                resto = 0L;
            } else {
                BigInteger[] divisao = calcularDivisaoComResto(total, peso, somaPesos);
                parte = divisao[0].longValueExact();
                resto = divisao[1].longValueExact();
            }
            partes.put(entrada.getKey(), parte);
            restos.put(entrada.getKey(), resto);
            somaPartesInteiras += parte;
        }

        long restantes = total - somaPartesInteiras;
        List<String> ordem = new ArrayList<>(pesos.keySet());
        ordem.sort((primeiro, segundo) -> {
            int porResto = restos.get(segundo).compareTo(restos.get(primeiro));
            return porResto != 0 ? porResto : primeiro.compareTo(segundo);
        });

        for (String comprador : ordem) {
            if (restantes == 0L) {
                break;
            }
            partes.put(comprador, partes.get(comprador) + 1L);
            restantes--;
        }
        return partes;
    }

    private static BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(2, ARREDONDAMENTO);
    }

    private static long emCentavos(BigDecimal valor) {
        return valor.movePointRight(2).longValueExact();
    }

    private static BigDecimal deCentavos(long valor) {
        return BigDecimal.valueOf(valor).movePointLeft(2).setScale(2, ARREDONDAMENTO);
    }

    private static BigInteger[] calcularDivisaoComResto(long total, long peso, long somaPesos) {
        return BigInteger.valueOf(total)
                .multiply(BigInteger.valueOf(peso))
                .divideAndRemainder(BigInteger.valueOf(somaPesos));
    }

    record Resultado(List<Pedido> pedidos, BigDecimal totalLote) {
    }
}

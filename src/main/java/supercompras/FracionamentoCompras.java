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
        Map<String, BigInteger> subtotalCentavos = new TreeMap<>();
        for (String comprador : compradores) {
            valoresPorComprador.put(comprador, new LinkedHashMap<>());
            subtotalCentavos.put(comprador, BigInteger.ZERO);
        }

        BigInteger totalLinhaCentavos = BigInteger.ZERO;
        for (String sku : lote.keySet()) {
            BigDecimal linha = arredondar(precos.get(sku).multiply(BigDecimal.valueOf(lote.get(sku))));
            BigInteger totalCentavos = emCentavos(linha);
            totalLinhaCentavos = totalLinhaCentavos.add(totalCentavos);

            Map<String, BigInteger> pesos = new TreeMap<>();
            BigInteger somaPesos = BigInteger.ZERO;
            for (String comprador : compradores) {
                Integer quantidade = listasDaRodada.get(comprador).get(sku);
                BigInteger peso = quantidade == null
                        ? BigInteger.ZERO
                        : BigInteger.valueOf(quantidade);
                pesos.put(comprador, peso);
                somaPesos = somaPesos.add(peso);
            }

            Map<String, BigInteger> parcelas = repartir(totalCentavos, pesos, somaPesos);
            for (String comprador : compradores) {
                BigInteger parcela = parcelas.get(comprador);
                BigDecimal valor = deCentavos(parcela);
                valoresPorComprador.get(comprador).put(sku, valor);
                subtotalCentavos.put(comprador, subtotalCentavos.get(comprador).add(parcela));
            }
        }

        BigInteger freteCentavos = emCentavos(arredondar(frete));
        Map<String, BigInteger> pesosFrete = new TreeMap<>();
        BigInteger somaSubtotais = BigInteger.ZERO;
        for (String comprador : compradores) {
            BigInteger peso = subtotalCentavos.get(comprador);
            pesosFrete.put(comprador, peso);
            somaSubtotais = somaSubtotais.add(peso);
        }
        Map<String, BigInteger> parcelasFrete = repartir(freteCentavos, pesosFrete, somaSubtotais);

        List<Pedido> pedidos = montarPedidos(compradores, listasDaRodada, valoresPorComprador,
                subtotalCentavos, parcelasFrete, mercado, protocolo);

        BigInteger totalLoteCentavos = totalLinhaCentavos.add(freteCentavos);
        return new Resultado(pedidos, deCentavos(totalLoteCentavos));
    }

    private static List<Pedido> montarPedidos(List<String> compradores,
                                               Map<String, Map<String, Integer>> listasDaRodada,
                                               Map<String, Map<String, BigDecimal>> valoresPorComprador,
                                               Map<String, BigInteger> subtotalCentavos,
                                               Map<String, BigInteger> parcelasFrete,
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

            BigInteger subtotal = subtotalCentavos.get(comprador);
            BigInteger freteComprador = parcelasFrete.get(comprador);
            pedido.setSubtotal(deCentavos(subtotal));
            pedido.setFrete(deCentavos(freteComprador));
            pedido.setTotal(deCentavos(subtotal.add(freteComprador)));
            pedido.congelar();
            pedidos.add(pedido);
        }
        return Collections.unmodifiableList(pedidos);
    }

    private static Map<String, BigInteger> repartir(BigInteger total,
                                                     Map<String, BigInteger> pesos,
                                                     BigInteger somaPesos) {
        Map<String, BigInteger> partes = new TreeMap<>();
        Map<String, BigInteger> restos = new TreeMap<>();
        BigInteger somaPartesInteiras = BigInteger.ZERO;

        for (Map.Entry<String, BigInteger> entrada : pesos.entrySet()) {
            BigInteger peso = entrada.getValue();
            BigInteger parte;
            BigInteger resto;
            if (somaPesos.signum() == 0) {
                parte = BigInteger.ZERO;
                resto = BigInteger.ZERO;
            } else {
                BigInteger[] divisao = total.multiply(peso)
                        .divideAndRemainder(somaPesos);
                parte = divisao[0];
                resto = divisao[1];
            }
            partes.put(entrada.getKey(), parte);
            restos.put(entrada.getKey(), resto);
            somaPartesInteiras = somaPartesInteiras.add(parte);
        }

        BigInteger restantes = total.subtract(somaPartesInteiras);
        List<String> ordem = new ArrayList<>(pesos.keySet());
        ordem.sort((primeiro, segundo) -> {
            int porResto = restos.get(segundo).compareTo(restos.get(primeiro));
            return porResto != 0 ? porResto : primeiro.compareTo(segundo);
        });

        for (String comprador : ordem) {
            if (restantes.signum() == 0) {
                break;
            }
            partes.put(comprador, partes.get(comprador).add(BigInteger.ONE));
            restantes = restantes.subtract(BigInteger.ONE);
        }
        return partes;
    }

    private static BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(2, ARREDONDAMENTO);
    }

    private static BigInteger emCentavos(BigDecimal valor) {
        return valor.movePointRight(2).toBigIntegerExact();
    }

    private static BigDecimal deCentavos(BigInteger valor) {
        return new BigDecimal(valor).movePointLeft(2).setScale(2, ARREDONDAMENTO);
    }

    record Resultado(List<Pedido> pedidos, BigDecimal totalLote) {
    }
}

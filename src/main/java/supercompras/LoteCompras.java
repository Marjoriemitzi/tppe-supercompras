package supercompras;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

final class LoteCompras {

    private LoteCompras() {
    }

    static Map<String, Integer> consolidar(Map<String, Map<String, Integer>> listasPorComprador) {
        Map<String, Integer> lote = new TreeMap<>();
        for (String comprador : listasPorComprador.keySet()) {
            Map<String, Integer> itens = listasPorComprador.get(comprador);
            for (String sku : itens.keySet()) {
                if (lote.containsKey(sku)) {
                    lote.put(sku, lote.get(sku) + itens.get(sku));
                } else {
                    lote.put(sku, itens.get(sku));
                }
            }
        }
        return Collections.unmodifiableMap(lote);
    }
}

package supercompras;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RepositorioEmMemoria implements PedidoRepositorio {

    private final List<Pedido> salvos = new ArrayList<>();
    private final Map<String, RuntimeException> falhasPorComprador = new HashMap<>();

    public RepositorioEmMemoria falharAoSalvar(String compradorId, RuntimeException excecao) {
        falhasPorComprador.put(compradorId, excecao);
        return this;
    }

    public List<Pedido> todosSalvos() {
        return Collections.unmodifiableList(salvos);
    }

    @Override
    public void salvar(Pedido pedido) {
        RuntimeException falha = falhasPorComprador.get(pedido.getCompradorId());
        if (falha != null) {
            throw falha;
        }
        salvos.add(pedido);
    }

    @Override
    public List<Pedido> buscarPorComprador(String compradorId) {
        List<Pedido> resultado = new ArrayList<>();
        for (Pedido p : salvos) {
            if (p.getCompradorId().equals(compradorId)) {
                resultado.add(p);
            }
        }
        return Collections.unmodifiableList(resultado);
    }
}

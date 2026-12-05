package supercompras;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Persiste os pedidos de uma rodada confirmada um a um, sem interromper na primeira falha,
 * consolidando as falhas em {@link PersistenciaException} com causa e excecoes suprimidas (RN-10).
 */
final class PersistenciaRodada {

    private static final Logger LOG = Logger.getLogger(PersistenciaRodada.class.getName());

    private PersistenciaRodada() {
    }

    static void salvarTodos(PedidoRepositorio repositorio, List<Pedido> pedidos,
                            String protocolo, String mercadoVencedor) {
        assert repositorio != null : "Repositorio obrigatorio para persistencia da rodada";
        assert pedidos != null : "Lista de pedidos nao pode ser nula";
        assert protocolo != null && !protocolo.isBlank() : "Protocolo confirmado deve ser preenchido";

        List<Pedido> pedidosOrdenados = new ArrayList<>(pedidos);
        pedidosOrdenados.sort(Comparator.comparing(Pedido::getCompradorId));

        List<RuntimeException> falhas = new ArrayList<>();
        for (Pedido pedido : pedidosOrdenados) {
            try {
                repositorio.salvar(pedido);
            } catch (RuntimeException e) {
                falhas.add(e);
            }
        }
        if (falhas.isEmpty()) {
            return;
        }

        PersistenciaException erro = construirExcecao(falhas, pedidos.size(), protocolo, mercadoVencedor);
        LOG.log(Level.WARNING, sanitizarLog("Falha parcial ao persistir rodada: "
                + falhas.size() + " de " + pedidos.size() + " pedido(s) nao foram salvos"));
        throw erro;
    }

    private static PersistenciaException construirExcecao(List<RuntimeException> falhas, int totalPedidos,
                                                          String protocolo, String mercadoVencedor) {
        String mensagem = "Falha ao salvar " + falhas.size() + " de " + totalPedidos
                + " pedido(s) da compra confirmada (protocolo=" + protocolo
                + ", mercado=" + mercadoVencedor + ")";
        PersistenciaException erro = new PersistenciaException(mensagem, falhas.get(0));
        for (int i = 1; i < falhas.size(); i++) {
            erro.addSuppressed(falhas.get(i));
        }
        return erro;
    }

    private static String sanitizarLog(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.replace('\r', ' ').replace('\n', ' ').replaceAll("\\p{Cntrl}", " ").trim();
    }
}

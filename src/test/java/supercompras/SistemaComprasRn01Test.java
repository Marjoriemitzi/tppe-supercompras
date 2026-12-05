package supercompras;

import static org.junit.Assert.*;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class SistemaComprasRn01Test {

    private SistemaCompras novoSistema() {
        return new SistemaCompras(List.of(), new RepositorioEmMemoria());
    }

    private void assertCompradorRejeitadoSemVazarEntrada(String compradorInvalido) {
        SistemaCompras sistema = novoSistema();
        try {
            sistema.receberLista(compradorInvalido, Map.of("LEI-0001", 1));
            fail("Deveria rejeitar compradorId invalido: " + compradorInvalido);
        } catch (EntradaInvalidaException e) {
            assertNotNull(e.getMessage());
            assertFalse(e.getMessage().isBlank());
            if (compradorInvalido != null && !compradorInvalido.isBlank()) {
                assertFalse("Mensagem nao pode ecoar entrada rejeitada",
                        e.getMessage().contains(compradorInvalido));
            }
            assertTrue("Estado nao deve ser alterado em caso de erro", sistema.listas.isEmpty());
        }
    }

    @Test
    public void aceitaCompradorIdValidoNoLimiteMinimoEMaximo() {
        SistemaCompras sistema = novoSistema();
        String idMinimo = "a1_"; // 3 chars
        String idMaximo = "a12345678901234567890123456.-_"; // 30 chars

        sistema.receberLista(idMinimo, Map.of("LEI-0001", 1));
        sistema.receberLista(idMaximo, Map.of("LEI-0001", 2));

        assertEquals(2, sistema.listas.size());
    }

    @Test
    public void rejeitaCompradorIdNuloOuVazioOuEspacos() {
        assertCompradorRejeitadoSemVazarEntrada(null);
        assertCompradorRejeitadoSemVazarEntrada("");
        assertCompradorRejeitadoSemVazarEntrada("   ");
        assertCompradorRejeitadoSemVazarEntrada("ana silva");
    }

    @Test
    public void rejeitaCompradorIdForaDoTamanhoPermitido() {
        assertCompradorRejeitadoSemVazarEntrada("ab"); // 2 chars
        assertCompradorRejeitadoSemVazarEntrada("a123456789012345678901234567890"); // 31 chars
    }

    @Test
    public void rejeitaCompradorIdComCaractereInicialInvalido() {
        assertCompradorRejeitadoSemVazarEntrada(".ana");
        assertCompradorRejeitadoSemVazarEntrada("_ana");
        assertCompradorRejeitadoSemVazarEntrada("-ana");
    }

    @Test
    public void rejeitaAtaquesComMaiusculasAcentosQuebraDeLinhaEUnicode() {
        assertCompradorRejeitadoSemVazarEntrada("Ana");
        assertCompradorRejeitadoSemVazarEntrada("joão");
        assertCompradorRejeitadoSemVazarEntrada("ana\nadmin");
        assertCompradorRejeitadoSemVazarEntrada("ana\r\nFAKE");
        assertCompradorRejeitadoSemVazarEntrada("\u0661\u0662\u0663"); // digitos arabes Unicode
    }
}

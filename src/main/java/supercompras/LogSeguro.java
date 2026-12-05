package supercompras;

import java.util.logging.Level;
import java.util.logging.Logger;


public final class LogSeguro {

    private static final Logger LOGGER = Logger.getLogger(LogSeguro.class.getName());

    private LogSeguro() {
    }

    public static String sanitizar(String texto) {
        if (texto == null) {
            return "";
        }
        return texto
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replaceAll("\\p{Cntrl}", " ")
                .trim();
    }

    public static void aviso(String mensagem) {
        LOGGER.log(Level.WARNING, sanitizar(mensagem));
    }
}
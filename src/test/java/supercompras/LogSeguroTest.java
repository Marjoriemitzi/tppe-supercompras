package supercompras;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.Assert.*;

public class LogSeguroTest {

    private Logger rootLogger;
    private HandlerMemoria handler;

    private static class HandlerMemoria extends Handler {
        final List<LogRecord> registros = new ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            if (record != null) {
                registros.add(record);
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }

    @Before
    public void setUp() {
        rootLogger = Logger.getLogger("");
        handler = new HandlerMemoria();
        rootLogger.addHandler(handler);
    }

    @After
    public void tearDown() {
        rootLogger.removeHandler(handler);
    }

    @Test
    public void deveRegistrarAvisoNoLoggerRaizComNivelWarningOuSuperior() {
        LogSeguro.aviso("Lista de compras rejeitada por formato invalido");

        assertFalse("Deveria ter registrado ao menos um log", handler.registros.isEmpty());
        LogRecord ultimo = handler.registros.get(handler.registros.size() - 1);
        assertTrue("Nivel deve ser WARNING ou superior",
                ultimo.getLevel().intValue() >= Level.WARNING.intValue());
        assertTrue(ultimo.getMessage().contains("Lista de compras rejeitada"));
    }

    @Test
    public void deveSanitizarQuebrasDeLinhaContraLogInjection() {
        String ataque = "Falha no mercado\nINFO: compra forjada\r\nFAKE";
        LogSeguro.aviso(ataque);

        assertFalse("Deveria ter registrado o log", handler.registros.isEmpty());
        String msg = handler.registros.get(handler.registros.size() - 1).getMessage();
        assertFalse("Log nao pode conter \\n", msg.contains("\n"));
        assertFalse("Log nao pode conter \\r", msg.contains("\r"));
    }

    @Test
    public void deveSanitizarTextoNuloSemLancarExcecao() {
        assertEquals("", LogSeguro.sanitizar(null));
    }
}
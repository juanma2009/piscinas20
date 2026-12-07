package com.bolsadeideas.springboot.app.controllers;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

/** Captura en memoria los eventos de log de una clase (Logback) para comprobar que los errores no se tragan. */
final class LogCaptura implements AutoCloseable {

    private final Logger logger;
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    LogCaptura(Class<?> clase) {
        this.logger = (Logger) LoggerFactory.getLogger(clase);
        appender.start();
        logger.addAppender(appender);
    }

    boolean hayEventoConTraza(Level nivel) {
        return appender.list.stream()
                .anyMatch(e -> e.getLevel() == nivel && e.getThrowableProxy() != null);
    }

    boolean hayEvento(Level nivel) {
        return appender.list.stream().anyMatch(e -> e.getLevel() == nivel);
    }

    @Override
    public void close() {
        logger.detachAppender(appender);
        appender.stop();
    }
}

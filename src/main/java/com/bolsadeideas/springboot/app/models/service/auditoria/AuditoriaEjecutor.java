package com.bolsadeideas.springboot.app.models.service.auditoria;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Ejecutor del registro de auditoría (spec D3): un hilo ({@code auditoria-1}) y cola acotada. Si la cola
 * está llena, el evento se descarta, se cuenta y se avisa en el log como mucho una vez por minuto: la acción
 * del usuario nunca espera ni falla por la auditoría.
 * <p>
 * No implementa {@link java.util.concurrent.Executor} a propósito: si fuera un bean de ese tipo, Spring
 * Boot dejaría de crear su {@code applicationTaskExecutor}.
 */
public class AuditoriaEjecutor {

    private static final Logger log = LoggerFactory.getLogger(AuditoriaEjecutor.class);

    public static final int CAPACIDAD_POR_DEFECTO = 2000;
    public static final String NOMBRE_HILO = "auditoria-1";
    static final long INTERVALO_AVISO_MS = 60_000L;

    private final ThreadPoolExecutor pool;
    private final AtomicLong descartados = new AtomicLong();
    private final AtomicLong ultimoAviso = new AtomicLong(Long.MIN_VALUE);

    private AuditoriaEjecutor(int capacidad, boolean asincrono) {
        if (!asincrono) {
            this.pool = null;
            return;
        }
        this.pool = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(capacidad),
                r -> {
                    Thread t = new Thread(r, NOMBRE_HILO);
                    t.setDaemon(true);
                    return t;
                },
                (r, executor) -> descartar());
    }

    /** Ejecutor real: un hilo y cola de {@value #CAPACIDAD_POR_DEFECTO}. */
    public static AuditoriaEjecutor asincrono() {
        return new AuditoriaEjecutor(CAPACIDAD_POR_DEFECTO, true);
    }

    /** Ejecutor real con otra capacidad de cola (tests). */
    public static AuditoriaEjecutor asincrono(int capacidad) {
        return new AuditoriaEjecutor(capacidad, true);
    }

    /** Ejecuta en el hilo que llama (tests). */
    public static AuditoriaEjecutor sincrono() {
        return new AuditoriaEjecutor(0, false);
    }

    /** Encola la tarea; si no cabe, la descarta y avisa. Nunca lanza. */
    public void ejecutar(Runnable tarea) {
        if (pool == null) {
            tarea.run();
            return;
        }
        try {
            pool.execute(tarea);
        } catch (RejectedExecutionException e) {
            descartar();
        }
    }

    private void descartar() {
        long total = descartados.incrementAndGet();
        long ahora = System.currentTimeMillis();
        long anterior = ultimoAviso.get();
        if ((anterior == Long.MIN_VALUE || ahora - anterior >= INTERVALO_AVISO_MS)
                && ultimoAviso.compareAndSet(anterior, ahora)) {
            log.warn("Auditoría: cola llena, {} eventos descartados", total);
        }
    }

    /** Eventos descartados desde el arranque. */
    public long getDescartados() {
        return descartados.get();
    }

    /** Al parar la aplicación, espera hasta 5 s a vaciar la cola. */
    @PreDestroy
    public void cerrar() {
        if (pool == null) {
            return;
        }
        pool.shutdown();
        try {
            if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                int pendientes = pool.shutdownNow().size();
                log.warn("Auditoría: se pierden {} eventos pendientes al parar", pendientes);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            int pendientes = pool.shutdownNow().size();
            log.warn("Auditoría: parada interrumpida, se pierden {} eventos pendientes", pendientes);
        }
    }
}

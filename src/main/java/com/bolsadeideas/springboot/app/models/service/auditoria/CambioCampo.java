package com.bolsadeideas.springboot.app.models.service.auditoria;

import java.util.Objects;

/**
 * Cambio de un campo para {@code AuditoriaService.registrarAccion} (P-120, spec D3/D5). Inmutable.
 * Los valores se convierten a texto en el hilo que llama.
 */
public final class CambioCampo {

    private final String antes;
    private final String despues;
    private final boolean oculto;
    private final boolean soloModificado;

    private CambioCampo(String antes, String despues, boolean oculto, boolean soloModificado) {
        this.antes = antes;
        this.despues = despues;
        this.oculto = oculto;
        this.soloModificado = soloModificado;
    }

    /** Cambio con valores antes y después (si el campo es de la lista negra, se oculta igualmente). */
    public static CambioCampo de(Object antes, Object despues) {
        return new CambioCampo(antes == null ? null : String.valueOf(antes),
                despues == null ? null : String.valueOf(despues), false, false);
    }

    /** Campo sensible: se guarda "valor oculto". */
    public static CambioCampo oculto() {
        return new CambioCampo(null, null, true, false);
    }

    /** Dato personal de un cliente: se guarda "modificado" sin valores. */
    public static CambioCampo modificado() {
        return new CambioCampo(null, null, false, true);
    }

    public String getAntes() {
        return antes;
    }

    public String getDespues() {
        return despues;
    }

    public boolean isOculto() {
        return oculto;
    }

    public boolean isSoloModificado() {
        return soloModificado;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CambioCampo)) {
            return false;
        }
        CambioCampo that = (CambioCampo) o;
        return oculto == that.oculto && soloModificado == that.soloModificado
                && Objects.equals(antes, that.antes) && Objects.equals(despues, that.despues);
    }

    @Override
    public int hashCode() {
        return Objects.hash(antes, despues, oculto, soloModificado);
    }
}

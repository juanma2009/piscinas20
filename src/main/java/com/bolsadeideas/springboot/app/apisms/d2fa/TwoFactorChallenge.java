package com.bolsadeideas.springboot.app.apisms.d2fa;

import java.io.Serializable;
import java.time.Instant;

/**
 * Reto de verificación en dos pasos guardado en la sesión del servidor.
 * Solo contiene la sal y el hash del código, nunca el código en claro.
 */
public class TwoFactorChallenge implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String username;
    private byte[] salt;
    private byte[] codeHash;
    private Instant expiresAt;
    private int attempts;
    private int resends;

    TwoFactorChallenge(String username, byte[] salt, byte[] codeHash, Instant expiresAt) {
        this.username = username;
        this.salt = salt.clone();
        this.codeHash = codeHash.clone();
        this.expiresAt = expiresAt;
    }

    public String getUsername() {
        return username;
    }

    byte[] getSalt() {
        return salt.clone();
    }

    byte[] getCodeHash() {
        return codeHash.clone();
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public int getResends() {
        return resends;
    }

    void registrarIntentoFallido() {
        attempts++;
    }

    /** Sustituye el código por uno nuevo (reenvío): nueva sal, nueva caducidad e intentos a cero. */
    void renovar(byte[] nuevaSal, byte[] nuevoHash, Instant nuevaCaducidad) {
        this.salt = nuevaSal.clone();
        this.codeHash = nuevoHash.clone();
        this.expiresAt = nuevaCaducidad;
        this.attempts = 0;
        this.resends++;
    }
}

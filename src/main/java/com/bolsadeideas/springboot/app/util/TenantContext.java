package com.bolsadeideas.springboot.app.util;

public class TenantContext {
    private static final ThreadLocal<Long> currentTenant = new ThreadLocal<>();

    public static void setCurrentTenant(Long tenantId) {
        currentTenant.set(tenantId);
    }

    public static Long getCurrentTenant() {
        return currentTenant.get();
    }

    public static Long requireTenant() {
        Long id = currentTenant.get();
        if (id == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
        return id;
    }

    public static void clear() {
        currentTenant.remove();
    }
}

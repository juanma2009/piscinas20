package com.bolsadeideas.springboot.app.controllers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Controller
@RequestMapping("/superadmin/sistema")
public class SistemaAdminController {
    @Value("${app.base-url:http://localhost:8080}") private String urlAplicacion;
    @Value("${server.port:8080}") private String puerto;

    @GetMapping
    public String sistema(Model model) {
        List<String> direcciones = new ArrayList<>();
        try {
            for (NetworkInterface interfaz : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!interfaz.isUp() || interfaz.isLoopback()) continue;
                for (InetAddress ip : Collections.list(interfaz.getInetAddresses())) {
                    if (ip instanceof java.net.Inet4Address && !ip.isLoopbackAddress()) {
                        direcciones.add(interfaz.getName() + ": " + ip.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {
            direcciones.add("No disponibles en este servidor");
        }
        model.addAttribute("titulo", "Estado del sistema");
        model.addAttribute("urlAplicacion", urlAplicacion);
        model.addAttribute("puerto", puerto);
        model.addAttribute("direcciones", direcciones);
        model.addAttribute("inicioProceso", java.time.Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime()));
        return "superadmin/sistema";
    }
}

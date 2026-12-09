package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.*;
import com.bolsadeideas.springboot.app.models.entity.*;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import net.sf.jasperreports.engine.design.*;
import org.springframework.stereotype.Service;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.transaction.annotation.Transactional;
import javax.mail.MessagingException;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class GestorService {
    private final GestorRepository gestorRepo; private final EmpresaRepository empresaRepo; private final EnvioGestorRepository envioRepo;
    private final IFacturaDao facturaRepo; private final GastoTallerRepository gastoRepo; private final CompraInventarioRepository compraRepo; private final EmailService email; private final FacturaPdfService facturaPdfService;
    public GestorService(GestorRepository gestorRepo, EmpresaRepository empresaRepo, EnvioGestorRepository envioRepo, IFacturaDao facturaRepo, GastoTallerRepository gastoRepo, CompraInventarioRepository compraRepo, EmailService email, FacturaPdfService facturaPdfService) { this.gestorRepo=gestorRepo; this.empresaRepo=empresaRepo; this.envioRepo=envioRepo; this.facturaRepo=facturaRepo; this.gastoRepo=gastoRepo; this.compraRepo=compraRepo; this.email=email; this.facturaPdfService=facturaPdfService; }
    public Gestor gestorDe(Long empresaId) { return gestorRepo.findByEmpresaId(empresaId).orElseGet(() -> { Gestor g=new Gestor(); g.setEmpresa(empresaRepo.findById(empresaId).orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"))); return g; }); }
    public boolean coincideDestinatario(Long empresaId, Long gestorId, String nombre, String correo) {
        Gestor actual = gestorDe(empresaId);
        return actual.getId() != null && actual.isActivo()
                && Objects.equals(actual.getId(), gestorId)
                && Objects.equals(actual.getNombre(), nombre)
                && Objects.equals(actual.getEmail(), correo);
    }
    @Transactional public Gestor guardar(Long empresaId, Gestor entrada) { Gestor actual=gestorDe(empresaId); actual.setNombre(entrada.getNombre()); actual.setDireccion(entrada.getDireccion()); actual.setTelefono(entrada.getTelefono()); actual.setWeb(entrada.getWeb()); actual.setEmail(entrada.getEmail()); actual.setObservaciones(entrada.getObservaciones()); actual.setCuota(entrada.getCuota()==null?BigDecimal.ZERO:entrada.getCuota()); actual.setDiasAntelacionCierre(entrada.getDiasAntelacionCierre()==null?7:Math.max(0, entrada.getDiasAntelacionCierre())); actual.setActivo(entrada.isActivo()); return gestorRepo.save(actual); }
    @Transactional public void enviarFacturas(Long empresaId, Collection<Long> ids) throws Exception { List<Factura> facturas=new ArrayList<>(); for(Long id:ids) facturaRepo.findById(id).filter(f -> f.getEmpresa()!=null && empresaId.equals(f.getEmpresa().getId()) && !"SI".equalsIgnoreCase(f.getEnviadoagestor())).ifPresent(facturas::add); enviar(empresaId, facturas, null, false); }
    @Transactional public void reenviarFactura(Long empresaId, Long id) throws Exception {
        Factura factura = facturaRepo.findById(id)
                .filter(f -> f.getEmpresa() != null && empresaId.equals(f.getEmpresa().getId()))
                .orElseThrow(() -> new IllegalArgumentException("La factura no existe para la empresa activa."));
        enviar(empresaId, Collections.singletonList(factura), null, false);
    }
    @Transactional public boolean enviarTrimestre(Long empresaId, LocalDate hoy) throws Exception { LocalDate cierre=cierreActual(hoy); if (ChronoUnit.DAYS.between(hoy,cierre)>gestorDe(empresaId).getDiasAntelacionCierre()) return false; int trimestre=(cierre.getMonthValue()-1)/3+1; if(envioRepo.existsByEmpresaIdAndEjercicioAndTrimestre(empresaId,cierre.getYear(),trimestre)) return false; LocalDate desde=cierre.withDayOfMonth(1).minusMonths(2); List<Factura> fs=facturaRepo.findPendientesPorEmpresaYFechas(empresaId,desde.toString(),cierre.toString()); List<CompraInventario> compras=compraRepo.findByEmpresaIdAndFechaCompraBetweenAndEnviadoGestorFalse(empresaId,desde.atStartOfDay(),cierre.atTime(LocalTime.MAX)); List<GastoTaller> gastos=gastoRepo.findByEmpresaIdAndFechaBetweenAndEnviadoGestorFalse(empresaId,desde,cierre); enviar(empresaId,fs,compras,gastos,cierre,true); return true; }
    private void enviar(Long empresaId,List<Factura> facturas,LocalDate cierre,boolean registrar) throws Exception { enviar(empresaId,facturas,Collections.emptyList(),Collections.emptyList(),cierre,registrar); }
    private void enviar(Long empresaId,List<Factura> facturas,List<CompraInventario> compras,List<GastoTaller> gastos,LocalDate cierre,boolean registrar) throws Exception { Gestor g=gestorDe(empresaId); if(g.getId()==null||!g.isActivo()) throw new IllegalStateException("Configure un gestor activo antes de enviar documentación."); if(facturas.isEmpty()&&compras.isEmpty()&&gastos.isEmpty()) throw new IllegalStateException("No hay documentación pendiente para enviar."); byte[] zip=zipDocumentacion(facturas,compras,gastos); String periodo=cierre==null?"seleccion" : cierre.getYear()+"-T"+((cierre.getMonthValue()-1)/3+1); try { email.enviarDocumentacionGestor(g.getEmail(),"Documentación contable "+periodo,"Se adjunta la documentación de ventas, lotes y gastos.",zip,"documentacion-"+periodo+".zip"); } catch(MailAuthenticationException ex) { throw new IllegalStateException("Gmail rechazó el acceso. Configura MAIL_USER y MAIL_PASS con una contraseña de aplicación válida; la factura sigue pendiente.",ex); } catch(MessagingException ex) { throw new IllegalStateException("No se pudo enviar el correo; no se ha modificado ninguna factura.",ex); } for(Factura f:facturas){ f.setEnviadoagestor("SI"); facturaRepo.save(f); } for(CompraInventario c:compras){c.setEnviadoGestor(true);compraRepo.save(c);} for(GastoTaller gasto:gastos){gasto.setEnviadoGestor(true);gastoRepo.save(gasto);} if(registrar){ EnvioGestor e=new EnvioGestor(); e.setEmpresa(g.getEmpresa()); e.setEjercicio(cierre.getYear()); e.setTrimestre((cierre.getMonthValue()-1)/3+1); e.setEnviadoEn(new Date()); e.setDestinatario(g.getEmail()); envioRepo.save(e); } }
    private byte[] zipDocumentacion(List<Factura> facturas,List<CompraInventario> compras,List<GastoTaller> gastos) throws Exception { ByteArrayOutputStream out=new ByteArrayOutputStream(); try(ZipOutputStream zip=new ZipOutputStream(out)){ for(Factura f:facturas){ zip.putNextEntry(new ZipEntry("ventas/factura-"+f.getId()+".pdf")); zip.write(pdfParaGestor(f)); zip.closeEntry(); } for(CompraInventario c:compras){ zip.putNextEntry(new ZipEntry("lotes/compra-"+c.getId()+".pdf")); zip.write(pdfDocumento("COMPRA / LOTE",c.getFechaCompra().toLocalDate().toString(),c.getProveedor()==null?"Sin proveedor":c.getProveedor().getVnombre(),c.getNumAlbaran(),c.getPrecioTotal())); zip.closeEntry(); } for(GastoTaller gasto:gastos){ zip.putNextEntry(new ZipEntry("gastos/gasto-"+gasto.getId()+".pdf")); zip.write(pdfDocumento("GASTO DE TALLER",gasto.getFecha().toString(),gasto.getProveedor()==null?"Sin proveedor":gasto.getProveedor().getVnombre(),gasto.getConcepto()+" "+(gasto.getReferenciaFactura()==null?"":gasto.getReferenciaFactura()),gasto.getImporte().doubleValue())); zip.closeEntry(); } } return out.toByteArray(); }
    /** P-133 (F5): el gestor recibe el PDF emitido (el entregado al cliente); solo se regenera si no se guardó. */
    private byte[] pdfParaGestor(Factura f) { byte[] emitido=f.getPdfEmitido(); return emitido!=null && emitido.length>0 ? emitido : facturaPdfService.generar(f); }
    private byte[] pdfDocumento(String titulo,String fecha,String tercero,String referencia,Double importe) throws JRException { Factura f=new Factura(); f.setNfactura(titulo+" - "+referencia); f.setDfechaFactura(fecha); f.setItems(Collections.emptyList()); return pdfTexto(titulo,tercero,fecha,importe); }
    private byte[] pdfTexto(String titulo,String tercero,String fecha,Double importe) throws JRException { Map<String,Object> p=new HashMap<>(); p.put("titulo",titulo); p.put("cliente",tercero); p.put("fecha",fecha); p.put("total",String.format(Locale.US,"%.2f EUR",importe)); p.put("sello","DOCUMENTO PARA GESTOR"); JasperDesign d=new JasperDesign(); d.setName("documentoGestor"); d.setPageWidth(595); d.setPageHeight(842); d.setColumnWidth(515); d.setLeftMargin(40); d.setRightMargin(40); d.setTopMargin(45); d.setBottomMargin(45); for(String n:Arrays.asList("titulo","cliente","fecha","total","sello")){ JRDesignParameter x=new JRDesignParameter(); x.setName(n); x.setValueClass(String.class); d.addParameter(x); } JRDesignBand b=new JRDesignBand(); b.setHeight(180); String[] values={"$P{titulo}","\"Proveedor / concepto: \" + $P{cliente}","\"Fecha: \" + $P{fecha}","\"Importe: \" + $P{total}","$P{sello}"}; int y=0; for(String v:values){ JRDesignTextField t=new JRDesignTextField();t.setX(0);t.setY(y);t.setWidth(500);t.setHeight(28);t.setExpression(new JRDesignExpression(v));b.addElement(t);y+=32;} d.setTitle(b); return JasperExportManager.exportReportToPdf(JasperFillManager.fillReport(JasperCompileManager.compileReport(d),p,new JREmptyDataSource())); }
    private LocalDate cierreActual(LocalDate fecha){ int mes=((fecha.getMonthValue()-1)/3+1)*3; return YearMonth.of(fecha.getYear(),mes).atEndOfMonth(); }
}

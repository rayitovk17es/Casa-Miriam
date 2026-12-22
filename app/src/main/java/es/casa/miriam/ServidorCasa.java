package es.casa.miriam;

import android.content.res.AssetManager;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Servidor web mínimo dentro de la app (solo para la wifi de casa).
 * - Sirve el panel para móviles (assets/movil.html) y sus imágenes.
 * - /api/... lo resuelve el propio panel de la tablet (JavaScript), que comprueba el PIN.
 * Así los datos siguen viviendo en un único sitio: la tablet.
 */
class ServidorCasa {

    static final int PUERTO = 8080;
    private static final int MAX_CUERPO = 64 * 1024;

    /** Quien responde a la API (el WebView del panel). Devuelve JSON o null si no está listo. */
    interface Api {
        String llamar(String ruta, String pin, String cuerpo);
    }

    private final AssetManager assets;
    private final Api api;
    private volatile boolean activo;
    private ServerSocket socket;

    ServidorCasa(AssetManager assets, Api api) {
        this.assets = assets;
        this.api = api;
    }

    void iniciar() {
        if (activo) return;
        activo = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                bucle();
            }
        }, "servidor-casa");
        t.setDaemon(true);
        t.start();
    }

    void parar() {
        activo = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignore) {
        }
    }

    private void bucle() {
        while (activo) {
            try {
                socket = new ServerSocket();
                socket.setReuseAddress(true);
                socket.bind(new InetSocketAddress(PUERTO));
                while (activo) {
                    final Socket s = socket.accept();
                    Thread h = new Thread(new Runnable() {
                        @Override
                        public void run() {
                            atender(s);
                        }
                    }, "cliente-casa");
                    h.setDaemon(true);
                    h.start();
                }
            } catch (Throwable e) {
                // Si el puerto falla (p. ej. la red cambia), se reintenta en unos segundos
                try {
                    if (socket != null) socket.close();
                } catch (IOException ignore) {
                }
                if (!activo) return;
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException ignore) {
                }
            }
        }
    }

    private void atender(Socket s) {
        try {
            s.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();

            String linea = leerLinea(in);
            if (linea == null || linea.isEmpty()) return;
            String[] partes = linea.split(" ");
            if (partes.length < 2) {
                responder(out, 400, "text/plain", "Petición no válida".getBytes("UTF-8"));
                return;
            }
            String metodo = partes[0].toUpperCase(Locale.ROOT);
            String ruta = partes[1];
            String consulta = "";
            int q = ruta.indexOf('?');
            if (q >= 0) {
                consulta = ruta.substring(q + 1);
                ruta = ruta.substring(0, q);
            }

            Map<String, String> cab = new HashMap<>();
            String h;
            while ((h = leerLinea(in)) != null && !h.isEmpty()) {
                int p = h.indexOf(':');
                if (p > 0) cab.put(h.substring(0, p).trim().toLowerCase(Locale.ROOT), h.substring(p + 1).trim());
            }

            int largo = 0;
            try {
                largo = Integer.parseInt(cab.containsKey("content-length") ? cab.get("content-length") : "0");
            } catch (NumberFormatException ignore) {
            }
            if (largo < 0 || largo > MAX_CUERPO) {
                responder(out, 413, "text/plain", "Demasiado grande".getBytes("UTF-8"));
                return;
            }
            byte[] cuerpo = new byte[largo];
            int leidos = 0;
            while (leidos < largo) {
                int n = in.read(cuerpo, leidos, largo - leidos);
                if (n < 0) break;
                leidos += n;
            }

            // Calendario para el iPhone (suscripción): el PIN va en la dirección (?k=PIN)
            if (ruta.equals("/calendario.ics")) {
                String r = api.llamar("GET /api/ics", parametro(consulta, "k"), "");
                String ics = null;
                try {
                    ics = new org.json.JSONObject(r).optString("ics", null);
                } catch (Throwable ignore) {
                }
                if (ics == null) {
                    responder(out, 403, "text/plain", "PIN incorrecto".getBytes("UTF-8"));
                } else {
                    responder(out, 200, "text/calendar; charset=utf-8", ics.getBytes("UTF-8"));
                }
                return;
            }

            if (ruta.startsWith("/api/")) {
                String pin = cab.containsKey("x-pin") ? cab.get("x-pin") : "";
                String r = api.llamar(metodo + " " + ruta, pin, new String(cuerpo, 0, leidos, "UTF-8"));
                if (r == null || r.equals("null")) {
                    responder(out, 503, "application/json", "{\"error\":\"tablet\"}".getBytes("UTF-8"));
                } else {
                    responder(out, 200, "application/json; charset=utf-8", r.getBytes("UTF-8"));
                }
                return;
            }

            if (!metodo.equals("GET") && !metodo.equals("HEAD")) {
                responder(out, 405, "text/plain", "Método no permitido".getBytes("UTF-8"));
                return;
            }
            String archivo;
            String tipo;
            switch (ruta) {
                case "/":
                case "/index.html":
                    archivo = "movil.html";
                    tipo = "text/html; charset=utf-8";
                    break;
                case "/nena.webp":
                    archivo = "nena.webp";
                    tipo = "image/webp";
                    break;
                case "/nena_moneda.png":
                    archivo = "nena_moneda.png";
                    tipo = "image/png";
                    break;
                case "/iconos.svg":
                    archivo = "iconos.svg";
                    tipo = "image/svg+xml";
                    break;
                case "/suscribir":
                    archivo = "suscribir.html";
                    tipo = "text/html; charset=utf-8";
                    break;
                case "/icono.png":
                case "/apple-touch-icon.png":
                case "/apple-touch-icon-precomposed.png":
                    archivo = "icono.png";
                    tipo = "image/png";
                    break;
                case "/manifest.json":
                    archivo = "manifest.json";
                    tipo = "application/manifest+json";
                    break;
                default:
                    responder(out, 404, "text/plain", "No encontrado".getBytes("UTF-8"));
                    return;
            }
            responder(out, 200, tipo, leerAsset(archivo));
        } catch (Throwable ignore) {
        } finally {
            try {
                s.close();
            } catch (IOException ignore) {
            }
        }
    }

    private byte[] leerAsset(String nombre) throws IOException {
        InputStream a = assets.open(nombre);
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = a.read(buf)) > 0) b.write(buf, 0, n);
            return b.toByteArray();
        } finally {
            a.close();
        }
    }

    private static String leerLinea(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 8192) throw new IOException("línea demasiado larga");
        }
        if (c < 0 && sb.length() == 0) return null;
        return sb.toString();
    }

    private static void responder(OutputStream out, int codigo, String tipo, byte[] datos) throws IOException {
        String estado;
        switch (codigo) {
            case 200: estado = "OK"; break;
            case 400: estado = "Bad Request"; break;
            case 404: estado = "Not Found"; break;
            case 405: estado = "Method Not Allowed"; break;
            case 403: estado = "Forbidden"; break;
            case 413: estado = "Payload Too Large"; break;
            default: estado = "Service Unavailable";
        }
        String cab = "HTTP/1.1 " + codigo + " " + estado + "\r\n" +
                "Content-Type: " + tipo + "\r\n" +
                "Content-Length: " + datos.length + "\r\n" +
                "Cache-Control: no-store\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Connection: close\r\n\r\n";
        out.write(cab.getBytes("UTF-8"));
        out.write(datos);
        out.flush();
    }

    private static String parametro(String consulta, String nombre) {
        for (String par : consulta.split("&")) {
            int i = par.indexOf('=');
            if (i > 0 && par.substring(0, i).equals(nombre)) {
                try {
                    return java.net.URLDecoder.decode(par.substring(i + 1), "UTF-8");
                } catch (Throwable e) {
                    return "";
                }
            }
        }
        return "";
    }

    /** Dirección del panel en la wifi de casa, p. ej. http://192.168.1.40:8080 ("" si no hay red). */
    static String direccion() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        return "http://" + a.getHostAddress() + ":" + PUERTO;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return "";
    }
}

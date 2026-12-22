package es.casa.miriam;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Looper;
import android.net.Uri;
import android.provider.MediaStore;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Panel de casa a pantalla completa.
 * Muestra assets/casa-tablet.html en un WebView, sin barras del sistema,
 * con la pantalla siempre encendida y sin poder salir con "Atrás".
 */
public class MainActivity extends Activity {

    private static final String PANEL = "file:///android_asset/casa-tablet.html";
    private WebView web;
    private ServidorCasa servidor;
    /** Última ubicación conocida en JSON ({"lat","lon","ciudad","t"}) para el tiempo del panel. */
    private volatile String ubicacionJson = "";

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            arrancar();
        } catch (Throwable t) {
            mostrarError(t);
        }
    }

    private void arrancar() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
        } else {
            w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        }

        web = new WebView(this);
        web.setBackgroundColor(0xFF111418);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);              // localStorage: aquí se guardan las listas
        s.setAllowFileAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true); // el panel local habla con ntfy y Open-Meteo
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setTextZoom(100);                        // ignora el tamaño de letra del sistema
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);

        web.addJavascriptInterface(new Puente(), "Tablet");
        web.setWebViewClient(new ClienteWeb());
        web.loadUrl(PANEL);

        ocultarBarras();
        pedirPermisoCopia();
        pedirPermisoUbicacion();

        // Panel para los móviles en la wifi de casa (http://IP-de-la-tablet:8080)
        servidor = new ServidorCasa(getAssets(), new ServidorCasa.Api() {
            @Override
            public String llamar(String ruta, String pin, String cuerpo) {
                return llamarPanel(ruta, pin, cuerpo);
            }
        });
        servidor.iniciar();
    }

    /** Pasa una petición del móvil al panel (JavaScript) y espera su respuesta (JSON). */
    private String llamarPanel(String ruta, String pin, String cuerpo) {
        final String js = "(typeof casaApi === 'function') ? casaApi(" + JSONObject.quote(ruta) + ","
                + JSONObject.quote(pin) + "," + JSONObject.quote(cuerpo) + ") : null";
        final String[] res = new String[1];
        final CountDownLatch listo = new CountDownLatch(1);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (web == null) {
                    listo.countDown();
                    return;
                }
                web.evaluateJavascript(js, new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String v) {
                        res[0] = v;
                        listo.countDown();
                    }
                });
            }
        });
        try {
            if (!listo.await(8, TimeUnit.SECONDS)) return null;
        } catch (InterruptedException e) {
            return null;
        }
        return res[0];
    }

    /** La copia de seguridad va a Descargas: en Android 6-9 hace falta el permiso de almacenamiento. */
    private void pedirPermisoCopia() {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
        }
    }

    // ----------------------------------------------------------------
    //  Ubicación (para que el tiempo sea el del sitio donde está la tablet)
    // ----------------------------------------------------------------
    private static final int PEDIR_UBICACION = 2;

    private boolean tienePermisoUbicacion() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void pedirPermisoUbicacion() {
        if (tienePermisoUbicacion()) {
            actualizarUbicacion();
        } else if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION}, PEDIR_UBICACION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int peticion, String[] permisos, int[] resultados) {
        super.onRequestPermissionsResult(peticion, permisos, resultados);
        if (peticion == PEDIR_UBICACION && tienePermisoUbicacion()) actualizarUbicacion();
    }

    /** Coge la última ubicación conocida y pide una nueva (wifi o GPS). */
    @SuppressLint("MissingPermission")
    private void actualizarUbicacion() {
        if (!tienePermisoUbicacion()) return;
        try {
            final LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            if (lm == null) return;
            Location mejor = null;
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (mejor == null || l.getTime() > mejor.getTime())) mejor = l;
            }
            if (mejor != null) guardarUbicacion(mejor);
            String prov = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                    : lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
            if (prov == null) return;
            lm.requestSingleUpdate(prov, new LocationListener() {
                @Override
                public void onLocationChanged(Location l) {
                    guardarUbicacion(l);
                }

                @Override
                public void onStatusChanged(String p, int s, Bundle b) {
                }

                @Override
                public void onProviderEnabled(String p) {
                }

                @Override
                public void onProviderDisabled(String p) {
                }
            }, Looper.getMainLooper());
        } catch (Throwable ignore) {
        }
    }

    /** Guarda la ubicación y busca el nombre de la ciudad (en segundo plano, necesita internet). */
    private void guardarUbicacion(final Location l) {
        final double lat = l.getLatitude(), lon = l.getLongitude();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String ciudad = "";
                try {
                    if (Geocoder.isPresent()) {
                        List<Address> r = new Geocoder(MainActivity.this, new Locale("es", "ES")).getFromLocation(lat, lon, 1);
                        if (r != null && !r.isEmpty()) {
                            Address a = r.get(0);
                            ciudad = a.getLocality() != null ? a.getLocality()
                                    : a.getSubAdminArea() != null ? a.getSubAdminArea() : "";
                        }
                    }
                } catch (Throwable ignore) {
                }
                try {
                    JSONObject o = new JSONObject();
                    o.put("lat", lat);
                    o.put("lon", lon);
                    o.put("ciudad", ciudad);
                    o.put("t", System.currentTimeMillis());
                    ubicacionJson = o.toString();
                } catch (Throwable ignore) {
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (web != null) web.evaluateJavascript("typeof ubicacionLista === 'function' && ubicacionLista()", null);
                    }
                });
            }
        }).start();
    }

    private long ultimaPeticionUbicacion = 0;

    private static final String NOMBRE_COPIA = "casa-nena-copia.json";
    private static final int PEDIR_COPIA = 77;

    private static File archivoCopia() {
        File d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        return new File(d, NOMBRE_COPIA);
    }

    /** Android 10 o superior: la copia de Descargas se gestiona con MediaStore (sin permisos). */
    @TargetApi(29)
    private Uri uriCopia(boolean crear) {
        ContentResolver cr = getContentResolver();
        Uri col = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        Cursor c = cr.query(col, new String[]{MediaStore.Downloads._ID},
                MediaStore.Downloads.DISPLAY_NAME + "=?", new String[]{NOMBRE_COPIA}, null);
        if (c != null) {
            try {
                if (c.moveToFirst()) return Uri.withAppendedPath(col, String.valueOf(c.getLong(0)));
            } finally {
                c.close();
            }
        }
        if (!crear) return null;
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.DISPLAY_NAME, NOMBRE_COPIA);
        v.put(MediaStore.Downloads.MIME_TYPE, "application/json");
        v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/");
        return cr.insert(col, v);
    }

    private static String leerTodo(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        } finally {
            in.close();
        }
        return out.toString("UTF-8");
    }

    /** El usuario ha elegido un archivo de copia (p. ej. tras reinstalar): se le pasa al panel. */
    @Override
    protected void onActivityResult(int peticion, int resultado, Intent datos) {
        super.onActivityResult(peticion, resultado, datos);
        if (peticion != PEDIR_COPIA || resultado != RESULT_OK || datos == null || datos.getData() == null || web == null) return;
        try {
            String texto = leerTodo(getContentResolver().openInputStream(datos.getData()));
            web.evaluateJavascript("copiaElegida(" + JSONObject.quote(texto) + ")", null);
        } catch (Throwable t) {
            web.evaluateJavascript("pie('No se pudo leer ese archivo', true)", null);
        }
    }

    /** Si algo falla al abrir, muestra el error en pantalla en vez de cerrarse. */
    private void mostrarError(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        TextView tv = new TextView(this);
        tv.setText("CASA no pudo arrancar:\n\n" + t + "\n\n" + sw.toString());
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(13);
        tv.setPadding(28, 40, 28, 40);
        tv.setTextIsSelectable(true);
        tv.setGravity(Gravity.TOP);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF7A1F1F);
        sv.addView(tv);
        try {
            setContentView(sv);
        } catch (Throwable ignore) {
        }
    }

    /** Lo que el panel (JavaScript) puede pedirle a la tablet. */
    /** Lee una dirección de la API de GitHub con el permiso de solo lectura. */
    private String leerGitHub(String url) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        c.setRequestProperty("Authorization", "Bearer " + BuildConfig.ACTUALIZAR_TOKEN);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "CasaNena");
        c.setConnectTimeout(15000); c.setReadTimeout(20000);
        try {
            if (c.getResponseCode() != 200) throw new Exception("GitHub respondió " + c.getResponseCode() + (c.getResponseCode() == 401 ? " (el permiso ha caducado o no es válido)" : ""));
            InputStream in = c.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            in.close();
            return b.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    private void avisarJs(final String js) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() { if (web != null) web.evaluateJavascript(js, null); }
        });
    }

    private File carpetaFotos() {
        File d = new File(getFilesDir(), "fotos");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private class Puente {
        /** Brillo de la pantalla de 0.0 a 1.0; un valor negativo devuelve el del sistema. */
        @JavascriptInterface
        public void setBrillo(final float valor) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    WindowManager.LayoutParams lp = getWindow().getAttributes();
                    lp.screenBrightness = valor < 0
                            ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                            : Math.max(0.01f, Math.min(1f, valor));
                    getWindow().setAttributes(lp);
                }
            });
        }

        /** Guarda la copia de seguridad (JSON) en Descargas/casa-nena-copia.json. */
        @JavascriptInterface
        public boolean guardarCopia(String json) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    Uri u = uriCopia(true);
                    if (u == null) return false;
                    OutputStream o = getContentResolver().openOutputStream(u, "wt");
                    if (o == null) return false;
                    try {
                        o.write(json.getBytes("UTF-8"));
                    } finally {
                        o.close();
                    }
                    return true;
                }
                File f = archivoCopia();
                File dir = f.getParentFile();
                if (dir != null) dir.mkdirs();
                File tmp = new File(dir, NOMBRE_COPIA + ".tmp");
                FileOutputStream o = new FileOutputStream(tmp);
                try {
                    o.write(json.getBytes("UTF-8"));
                } finally {
                    o.close();
                }
                if (f.exists() && !f.delete()) return false;
                return tmp.renameTo(f);
            } catch (Throwable t) {
                return false;
            }
        }

        /** Lee la copia de seguridad; cadena vacía si no hay o no se puede leer. */
        @JavascriptInterface
        public String leerCopia() {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    Uri u = uriCopia(false);
                    return u == null ? "" : leerTodo(getContentResolver().openInputStream(u));
                }
                File f = archivoCopia();
                if (!f.exists()) return "";
                return leerTodo(new FileInputStream(f));
            } catch (Throwable t) {
                return "";
            }
        }

        /** Abre el selector de archivos para elegir una copia (sirve tras reinstalar). */
        @JavascriptInterface
        public void elegirCopia() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    try {
                        startActivityForResult(i, PEDIR_COPIA);
                    } catch (Throwable ignore) {
                    }
                }
            });
        }

        /** Ubicación de la tablet en JSON ("" si aún no hay). Pide una nueva como mucho cada 3 horas. */
        @JavascriptInterface
        public String ubicacion() {
            long ahora = System.currentTimeMillis();
            if (ahora - ultimaPeticionUbicacion > 3 * 3600 * 1000L) {
                ultimaPeticionUbicacion = ahora;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        actualizarUbicacion();
                    }
                });
            }
            return ubicacionJson;
        }

        /** Versión instalada, p. ej. "1.3". */
        @JavascriptInterface
        public String version() { return BuildConfig.VERSION_NAME; }

        /** true si la app puede descargarse sola las versiones nuevas (hay permiso de GitHub de solo lectura). */
        @JavascriptInterface
        public boolean actualizaSola() { return BuildConfig.ACTUALIZAR_TOKEN.length() > 0; }

        /** Mira en GitHub cuál es la última versión publicada y responde con versionDisponible(etiqueta, nueva). */
        @JavascriptInterface
        public void comprobarVersion() {
            if (!actualizaSola()) return;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        JSONObject r = new JSONObject(leerGitHub("https://api.github.com/repos/" + BuildConfig.REPO + "/releases/latest"));
                        final String tag = r.optString("tag_name", "");
                        final boolean nueva = tag.length() > 0 && !tag.startsWith("v" + BuildConfig.VERSION_NAME + "-");
                        avisarJs("typeof versionDisponible === 'function' && versionDisponible(" + JSONObject.quote(tag) + ", " + nueva + ")");
                    } catch (Exception e) { /* sin red: ya se mirará otro día */ }
                }
            }).start();
        }

        /** Descarga la última versión y abre el instalador. Sin permiso de GitHub, abre el enlace en el navegador. */
        @JavascriptInterface
        public void actualizar() {
            if (!actualizaSola()) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/" + BuildConfig.REPO + "/releases/latest/download/casa.apk")));
                        } catch (Exception e) {
                            avisarJs("actualizacionEstado('error', 'No hay navegador para abrir el enlace')");
                        }
                    }
                });
                return;
            }
            new Thread(new Runnable() {
                @Override
                public void run() {
                    java.net.HttpURLConnection c = null;
                    try {
                        avisarJs("actualizacionEstado('buscando', '')");
                        JSONObject r = new JSONObject(leerGitHub("https://api.github.com/repos/" + BuildConfig.REPO + "/releases/latest"));
                        org.json.JSONArray as = r.getJSONArray("assets");
                        String api = null;
                        for (int i = 0; i < as.length(); i++) if ("casa.apk".equals(as.getJSONObject(i).optString("name"))) api = as.getJSONObject(i).getString("url");
                        if (api == null) throw new Exception("La última versión no trae casa.apk");
                        // 1) GitHub responde con una redirección a un enlace temporal; 2) ese enlace se descarga sin el permiso
                        c = (java.net.HttpURLConnection) new java.net.URL(api).openConnection();
                        c.setInstanceFollowRedirects(false);
                        c.setRequestProperty("Authorization", "Bearer " + BuildConfig.ACTUALIZAR_TOKEN);
                        c.setRequestProperty("Accept", "application/octet-stream");
                        c.setRequestProperty("User-Agent", "CasaNena");
                        c.setConnectTimeout(15000); c.setReadTimeout(30000);
                        int cod = c.getResponseCode();
                        String destino = c.getHeaderField("Location");
                        if (cod / 100 == 3 && destino != null) {
                            c.disconnect();
                            c = (java.net.HttpURLConnection) new java.net.URL(destino).openConnection();
                            c.setRequestProperty("User-Agent", "CasaNena");
                            c.setConnectTimeout(15000); c.setReadTimeout(60000);
                            cod = c.getResponseCode();
                        }
                        if (cod != 200) throw new Exception("GitHub respondió " + cod);
                        long total = c.getContentLength(), hecho = 0; int ultimo = -1;
                        File f = ApkProvider.archivo(MainActivity.this);
                        InputStream in = c.getInputStream();
                        OutputStream out = new FileOutputStream(f);
                        byte[] buf = new byte[32768]; int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n); hecho += n;
                            int pct = total > 0 ? (int) (hecho * 100 / total) : -1;
                            if (pct != ultimo && pct % 5 == 0) { ultimo = pct; avisarJs("actualizacionEstado('bajando', '" + pct + "')"); }
                        }
                        out.close(); in.close();
                        avisarJs("actualizacionEstado('instalar', '')");
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Intent i = new Intent(Intent.ACTION_VIEW);
                                i.setDataAndType(Uri.parse("content://" + ApkProvider.AUTORIDAD + "/casa.apk"), "application/vnd.android.package-archive");
                                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                                try { startActivity(i); }
                                catch (Exception e) { avisarJs("actualizacionEstado('error', " + JSONObject.quote("No se pudo abrir el instalador: " + e.getMessage()) + ")"); }
                            }
                        });
                    } catch (Exception e) {
                        avisarJs("actualizacionEstado('error', " + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }).start();
        }

        /** Carpeta privada donde se guardan las fotos de la familia (file://…/fotos/). */
        @JavascriptInterface
        public String rutaFotos() {
            return "file://" + carpetaFotos().getAbsolutePath() + "/";
        }

        /** Descarga una foto (de Telegram) a la carpeta de fotos y avisa al panel con fotoGuardada(id, ok). */
        @JavascriptInterface
        public void guardarFoto(final String url, final String id) {
            if (id == null || !id.matches("[A-Za-z0-9_-]{1,40}")) return;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    boolean ok = false;
                    File destino = new File(carpetaFotos(), id + ".jpg"), tmp = new File(carpetaFotos(), id + ".tmp");
                    java.net.HttpURLConnection c = null;
                    try {
                        c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                        c.setConnectTimeout(15000); c.setReadTimeout(30000);
                        if (c.getResponseCode() == 200) {
                            InputStream in = c.getInputStream();
                            OutputStream out = new FileOutputStream(tmp);
                            byte[] buf = new byte[16384]; int n; long total = 0;
                            while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); total += n; if (total > 15L * 1024 * 1024) break; }
                            out.close(); in.close();
                            ok = total > 0 && total <= 15L * 1024 * 1024 && tmp.renameTo(destino);
                        }
                    } catch (Exception e) {
                        ok = false;
                    } finally {
                        if (c != null) c.disconnect();
                        if (tmp.exists()) tmp.delete();
                    }
                    final boolean fin = ok;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (web != null) web.evaluateJavascript("typeof fotoGuardada === 'function' && fotoGuardada('" + id + "', " + fin + ")", null);
                        }
                    });
                }
            }).start();
        }

        /** Borra una foto de la carpeta de fotos. */
        @JavascriptInterface
        public void borrarFoto(String id) {
            if (id == null || !id.matches("[A-Za-z0-9_-]{1,40}")) return;
            new File(carpetaFotos(), id + ".jpg").delete();
        }

        /** Dirección del panel para móviles en la wifi de casa ("" si no hay red). */
        @JavascriptInterface
        public String servidor() {
            return ServidorCasa.direccion();
        }

        @JavascriptInterface
        public void recargar() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    web.reload();
                }
            });
        }
    }

    private class ClienteWeb extends WebViewClient {
        // Cualquier enlace se queda dentro del panel
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return false;
        }

        @SuppressWarnings("deprecation")
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return false;
        }

        // Si el motor web se cae (poca memoria), se vuelve a abrir el panel
        @TargetApi(26)
        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            recreate();
            return true;
        }
    }

    @SuppressWarnings("deprecation")
    private void ocultarBarras() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) ocultarBarras();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        ocultarBarras();
    }

    // "Atrás" no cierra el panel
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
    }

    @Override
    protected void onDestroy() {
        if (servidor != null) servidor.parar();
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}

package com.diy.tv.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.Log;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.EnumMap;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * LAN web console for ORBIT TV. A tiny HTTP/1.1 server (no third-party server
 * dependency) that serves the phone page from assets/web and a small JSON API.
 * Every route carries an 8-character random token shown on the TV as a QR code.
 */
public class PhoneServer {

    private static final String TAG = "OrbitPhone";
    private static final String PREFS = "phone_page";
    private static final String KEY_TOKEN = "token";
    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final int PORT_START = 8790;
    private static final int PORT_COUNT = 10;
    private static final int MAX_BODY = 8 * 1024 * 1024;
    private static final String CSP =
            "default-src 'self'; img-src 'self' data: blob:; style-src 'self' 'unsafe-inline'; "
            + "script-src 'self'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'";

    public static final String KODI_M3U_PATH = "/storage/emulated/0/iptv-unicom.m3u";

    private static PhoneServer instance;

    private final Context appContext;
    private final java.lang.ref.WeakReference<MainActivity> hostRef;
    private final SharedPreferences prefs;
    private volatile String token;

    private ServerSocket serverSocket;
    private ExecutorService workers;
    private volatile boolean running;
    private int port;

    private PhoneServer(MainActivity host) {
        appContext = host.getApplicationContext();
        hostRef = new java.lang.ref.WeakReference<>(host);
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        token = loadToken();
    }

    public static synchronized PhoneServer start(MainActivity host) {
        stopLocked();
        PhoneServer s = new PhoneServer(host);
        if (s.bind()) {
            instance = s;
            return s;
        }
        s.shutdown();
        return null;
    }

    public static synchronized void stop() {
        stopLocked();
    }

    private static void stopLocked() {
        if (instance != null) {
            instance.shutdown();
            instance = null;
        }
    }

    public static synchronized PhoneServer getInstance() {
        return instance;
    }

    private boolean bind() {
        for (int p = PORT_START; p < PORT_START + PORT_COUNT; p++) {
            try {
                ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(p));
                serverSocket = ss;
                port = p;
                break;
            } catch (Exception ignored) {
            }
        }
        if (serverSocket == null) {
            Log.w(TAG, "no free port in " + PORT_START + ".." + (PORT_START + PORT_COUNT - 1));
            return false;
        }
        final ThreadFactory daemon = new ThreadFactory() {
            @Override public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "orbit-phone");
                t.setDaemon(true);
                return t;
            }
        };
        workers = Executors.newCachedThreadPool(daemon);
        running = true;
        Thread accept = new Thread(new Runnable() {
            @Override public void run() {
                while (running) {
                    try {
                        final Socket sock = serverSocket.accept();
                        sock.setSoTimeout(15000);
                        workers.execute(new Runnable() {
                            @Override public void run() { handle(sock); }
                        });
                    } catch (Exception e) {
                        if (running && serverSocket != null && !serverSocket.isClosed()) {
                            Log.w(TAG, "accept failed", e);
                        }
                    }
                }
            }
        }, "orbit-phone-accept");
        accept.setDaemon(true);
        accept.start();
        return true;
    }

    private void shutdown() {
        running = false;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) {
        }
        serverSocket = null;
        if (workers != null) workers.shutdownNow();
        workers = null;
    }

    private String loadToken() {
        String t = prefs.getString(KEY_TOKEN, null);
        if (t != null && t.length() == 8) return t;
        t = newToken();
        prefs.edit().putString(KEY_TOKEN, t).apply();
        return t;
    }

    private static String newToken() {
        SecureRandom rnd = new SecureRandom();
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) sb.append(ALPHABET.charAt(rnd.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    public String token() {
        return token;
    }

    /** Called from the TV dialog's "rotate token" button. */
    public String rotateToken() {
        String t = newToken();
        while (t.equals(token)) t = newToken();
        token = t;
        prefs.edit().putString(KEY_TOKEN, t).apply();
        return t;
    }

    public boolean isRunning() {
        return running && serverSocket != null && !serverSocket.isClosed();
    }

    public int port() {
        return port;
    }

    /** Current QR / connection address, computed from the live LAN address. */
    public String url() {
        String ip = lanAddress();
        if (ip == null || port == 0) return null;
        return "http://" + ip + ":" + port + "/" + token + "/";
    }

    public String addressText() {
        String ip = lanAddress();
        if (ip == null || port == 0) return null;
        return ip + ":" + port;
    }

    /** Prefer Wi-Fi, then Ethernet; never VPN / hotspot / benchmark tunnel ranges. */
    public static String lanAddress() {
        String wifi = null, eth = null, other = null;
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            while (ifs != null && ifs.hasMoreElements()) {
                NetworkInterface ni = ifs.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName().toLowerCase(Locale.ROOT);
                if (n.startsWith("tun") || n.startsWith("ppp") || n.startsWith("rmnet")
                        || n.startsWith("wifi-aware") || n.startsWith("dummy")) continue;
                for (java.net.InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (!(a instanceof Inet4Address)) continue;
                    if (a.isLoopbackAddress() || a.isLinkLocalAddress()) continue;
                    byte[] b = a.getAddress();
                    if ((b[0] & 0xff) == 198 && (b[1] & 0xfe) == 18) continue; // 198.18.0.0/15
                    String ip = a.getHostAddress();
                    if (n.startsWith("wlan") || n.startsWith("wifi") || n.startsWith("ap")) {
                        if (wifi == null) wifi = ip;
                    } else if (n.startsWith("eth") || n.startsWith("en")) {
                        if (eth == null) eth = ip;
                    } else if (other == null) {
                        other = ip;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return wifi != null ? wifi : (eth != null ? eth : other);
    }

    public static Bitmap qrBitmap(String text, int sizePx) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 1);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints);
            int n = m.getWidth();
            int quiet = 2;
            int total = n + quiet * 2;
            Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            c.drawColor(Color.WHITE);
            Paint p = new Paint();
            p.setColor(Color.BLACK);
            p.setStyle(Paint.Style.FILL);
            float scale = sizePx / (float) total;
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (m.get(x, y)) {
                        c.drawRect((x + quiet) * scale, (y + quiet) * scale,
                                (x + quiet + 1) * scale, (y + quiet + 1) * scale, p);
                    }
                }
            }
            return bmp;
        } catch (Exception e) {
            Log.w(TAG, "qr failed", e);
            return null;
        }
    }

    /* ================= HTTP ================= */

    private static class Resp {
        int status;
        String contentType;
        byte[] body;
        String extraHeader;
        Resp(int status, String contentType, byte[] body) {
            this.status = status; this.contentType = contentType; this.body = body;
        }
    }

    private static Resp json(int status, JSONObject o) {
        return new Resp(status, "application/json; charset=utf-8",
                o.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Resp json(JSONObject o) {
        return json(200, o);
    }

    private static Resp text(int status, String s) {
        return new Resp(status, "text/plain; charset=utf-8", s.getBytes(StandardCharsets.UTF_8));
    }

    private static Resp redirect(String location) {
        Resp r = new Resp(302, "text/plain; charset=utf-8", new byte[0]);
        r.extraHeader = "Location: " + location + "\r\n";
        return r;
    }

    private Resp asset(String name, String contentType) {
        try {
            InputStream in = appContext.getAssets().open("web/" + name);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return new Resp(200, contentType, out.toByteArray());
        } catch (Exception e) {
            return text(404, "Not found");
        }
    }

    private void handle(Socket sock) {
        try {
            // keep-alive: the phone page sends many tiny remote requests over one TCP connection
            sock.setSoTimeout(10000);
            InputStream in = new BufferedInputStream(sock.getInputStream());
            OutputStream out = sock.getOutputStream();
            while (true) {
                String req = readLine(in);
                if (req == null) break;
                if (req.isEmpty()) continue;
                String[] parts = req.split(" ");
                if (parts.length < 3) break;
                String method = parts[0].toUpperCase(Locale.ROOT);
                String rawPath = parts[1];
                int qi = rawPath.indexOf('?');
                String path = qi >= 0 ? rawPath.substring(0, qi) : rawPath;
                Map<String, String> headers = new HashMap<>();
                String line;
                while ((line = readLine(in)) != null && !line.isEmpty()) {
                    int c = line.indexOf(':');
                    if (c > 0) headers.put(line.substring(0, c).trim().toLowerCase(Locale.ROOT),
                            line.substring(c + 1).trim());
                }
                int len = 0;
                try {
                    String cl = headers.get("content-length");
                    if (cl != null) len = Integer.parseInt(cl);
                } catch (Exception ignored) {
                }
                if (len < 0 || len > MAX_BODY) {
                    writeResponse(out, text(413, "Payload too large"), false);
                    break;
                }
                byte[] body = new byte[len];
                int off = 0;
                while (off < len) {
                    int n = in.read(body, off, len - off);
                    if (n < 0) break;
                    off += n;
                }
                Resp resp;
                try {
                    resp = route(method, path, headers, body);
                } catch (Exception e) {
                    Log.w(TAG, "route failed: " + path, e);
                    resp = text(500, "Server error");
                }
                boolean keep = !"close".equalsIgnoreCase(headers.get("connection"));
                writeResponse(out, resp, keep);
                if (!keep) break;
            }
        } catch (Exception ignored) {
            // idle timeout or client closed the socket: normal for keep-alive
        } finally {
            try { sock.close(); } catch (Exception ignored) { }
        }
    }

    private Resp route(String method, String path, Map<String, String> headers, byte[] body) throws Exception {
        String prefix = "/" + token;
        if (path.equals(prefix)) return redirect(prefix + "/");
        if (!path.startsWith(prefix + "/")) return text(404, "Not found");
        String p = path.substring(prefix.length());
        MainActivity host = hostRef.get();
        if (host == null) return text(503, "Launcher unavailable");

        if (method.equals("GET")) {
            switch (p) {
                case "/":
                case "/index.html":
                    return asset("index.html", "text/html; charset=utf-8");
                case "/style.css":
                    return asset("style.css", "text/css; charset=utf-8");
                case "/app.js":
                    return asset("app.js", "application/javascript; charset=utf-8");
                case "/manifest.webmanifest":
                    return asset("manifest.webmanifest", "application/manifest+json; charset=utf-8");
                case "/icon.svg":
                    return asset("icon.svg", "image/svg+xml");
                case "/api/state":
                    return json(host.phoneState());
                case "/api/wallpaper": {
                    File f = new File(appContext.getFilesDir(), "wallpaper.img");
                    if (!f.exists()) return text(404, "no wallpaper");
                    InputStream in = new java.io.FileInputStream(f);
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    in.close();
                    return new Resp(200, "image/jpeg", bo.toByteArray());
                }
                default:
                    return text(404, "Not found");
            }
        }
        if (!method.equals("POST")) return text(405, "Method not allowed");

        switch (p) {
            case "/api/remote": {
                JSONObject o = parseJson(body);
                String cmd = o.optString("cmd", "");
                if (cmd.isEmpty()) return json(err("missing cmd"));
                host.phoneRemote(cmd);
                return json(ok());
            }
            case "/api/apps/launch": {
                JSONObject o = parseJson(body);
                String pkg = o.optString("pkg", "");
                if (pkg.isEmpty()) return json(err("missing pkg"));
                host.phoneLaunch(pkg);
                return json(ok());
            }
            case "/api/apps/config": {
                JSONObject o = parseJson(body);
                host.phoneSetWheelConfig(o.optJSONArray("order"), o.optJSONArray("hidden"));
                JSONObject r = ok();
                r.put("state", host.phoneState());
                return json(r);
            }
            case "/api/settings": {
                JSONObject o = parseJson(body);
                host.phoneSetPrefs(o);
                JSONObject r = ok();
                r.put("prefs", host.phoneState().optJSONObject("prefs"));
                return json(r);
            }
            case "/api/system": {
                JSONObject o = parseJson(body);
                String action = o.optString("action", "");
                if (action.isEmpty()) return json(err("missing action"));
                host.phoneSystemAction(action);
                return json(ok());
            }
            case "/api/wallpaper": {
                if (body.length < 100) return json(err("empty image"));
                File f = new File(appContext.getFilesDir(), "wallpaper.img");
                FileOutputStream fos = new FileOutputStream(f);
                fos.write(body);
                fos.close();
                host.phoneReloadWallpaper();
                return json(ok());
            }
            case "/api/wallpaper/reset": {
                File f = new File(appContext.getFilesDir(), "wallpaper.img");
                if (f.exists()) f.delete();
                host.phoneReloadWallpaper();
                return json(ok());
            }
            case "/api/kodi/playlist": {
                String text = new String(body, StandardCharsets.UTF_8);
                if (!text.contains("#EXTINF") && !text.startsWith("#EXTM3U")) {
                    return json(err("不是有效的 M3U 列表"));
                }
                return json(saveKodiPlaylist(text));
            }
            case "/api/screenshot": {
                // optional on-demand screenshot (root only); not used by the UI yet
                return json(err("unsupported"));
            }
            default:
                return text(404, "Not found");
        }
    }

    private JSONObject saveKodiPlaylist(String text) {
        JSONObject r = new JSONObject();
        int channels = 0;
        for (String line : text.split("\n")) {
            if (line.trim().startsWith("#EXTINF")) channels++;
        }
        String error = null;
        File tmp = new File(appContext.getFilesDir(), "kodi_playlist.tmp");
        try {
            FileOutputStream fos = new FileOutputStream(tmp);
            fos.write(text.getBytes(StandardCharsets.UTF_8));
            fos.close();
        } catch (Exception e) {
            try { r.put("ok", false); r.put("error", "本地缓存失败"); } catch (Exception ignored) { }
            return r;
        }
        boolean saved = false;
        MainActivity host = hostRef.get();
        boolean canWrite = host != null && host.hasStoragePermission();
        if (canWrite) {
            try {
                File target = new File(KODI_M3U_PATH);
                if (target.getParentFile() != null && target.getParentFile().exists()) {
                    FileOutputStream fos = new FileOutputStream(target);
                    fos.write(text.getBytes(StandardCharsets.UTF_8));
                    fos.close();
                    saved = true;
                } else {
                    error = "未找到 Kodi 目录";
                }
            } catch (Exception e) {
                error = e.getMessage();
            }
        } else {
            if (host != null) host.phoneRequestStoragePermission();
            error = "请在电视上允许「存储」权限后重试";
        }
        try {
            r.put("ok", saved);
            r.put("channels", channels);
            if (!saved) {
                r.put("needPermission", !canWrite);
                r.put("error", error != null ? error : "写入失败");
            }
        } catch (Exception ignored) {
        }
        return r;
    }

    private static JSONObject parseJson(byte[] body) {
        try {
            return new JSONObject(new String(body, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static JSONObject ok() {
        JSONObject o = new JSONObject();
        try { o.put("ok", true); } catch (Exception ignored) { }
        return o;
    }

    private static JSONObject err(String msg) {
        JSONObject o = new JSONObject();
        try { o.put("ok", false); o.put("error", msg); } catch (Exception ignored) { }
        return o;
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 8192) throw new IOException("header line too long");
        }
        if (c == -1 && b.size() == 0) return null;
        return new String(b.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static void writeResponse(OutputStream out, Resp r, boolean keepAlive) throws IOException {
        String reason;
        switch (r.status) {
            case 200: reason = "OK"; break;
            case 302: reason = "Found"; break;
            case 404: reason = "Not Found"; break;
            case 405: reason = "Method Not Allowed"; break;
            case 413: reason = "Payload Too Large"; break;
            case 503: reason = "Service Unavailable"; break;
            default: reason = "Error"; break;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(r.status).append(' ').append(reason).append("\r\n");
        sb.append("Content-Type: ").append(r.contentType).append("\r\n");
        sb.append("Content-Length: ").append(r.body.length).append("\r\n");
        sb.append("Connection: ").append(keepAlive ? "keep-alive" : "close").append("\r\n");
        if (keepAlive) sb.append("Keep-Alive: timeout=10\r\n");
        sb.append("Cache-Control: no-store\r\n");
        sb.append("X-Content-Type-Options: nosniff\r\n");
        sb.append("Referrer-Policy: no-referrer\r\n");
        sb.append("Content-Security-Policy: ").append(CSP).append("\r\n");
        if (r.extraHeader != null) sb.append(r.extraHeader);
        sb.append("\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
        if (r.body.length > 0) out.write(r.body);
        out.flush();
    }
}

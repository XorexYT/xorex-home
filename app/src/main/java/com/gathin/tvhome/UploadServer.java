package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Local change: the phone upload page, a small HTTP server on the home network. The page itself is public and holds
 * no data; everything else needs the PIN shown under Customisation on the TV. Plain HTTP, so it is for a home
 * network you trust. Files are written as the launcher, into the folder the wallpaper picker reads.
 */
final class UploadServer {
    static final int PORT = 8088;
    private static final String TAG = "UploadServer";
    private static final int MAX_HEADER = 8 * 1024;
    private static final int MAX_FAILURES = 5;
    private static final long LOCK_MS = 60_000;
    private static final long MIN_FREE_BYTES = 50 * 1024 * 1024;
    /** A little over 4K, the most the launcher will show. */
    private static final long MAX_PIXELS = 8_400_000;

    private final Context context;
    private final String pin;
    private final String session;
    private final SecureRandom random = new SecureRandom();
    private final ExecutorService requests = Executors.newFixedThreadPool(2);
    private final Object files = new Object();
    private int failures;
    private long lockedUntil;
    private ServerSocket socket;

    UploadServer(Context context, String pin) {
        this.context = context.getApplicationContext();
        this.pin = pin;
        byte[] token = new byte[24];
        random.nextBytes(token);
        session = hex(token);
    }

    void start() {
        Thread accept = new Thread(this::acceptLoop, "upload-server");
        accept.setDaemon(true);
        accept.start();
    }

    void stop() {
        ServerSocket open = socket;
        socket = null;
        try {
            if (open != null) open.close();
        } catch (IOException ignored) {
            // Closing is all that is left to do.
        }
        requests.shutdownNow();
    }

    private void acceptLoop() {
        try (ServerSocket server = new ServerSocket()) {
            server.setReuseAddress(true);
            server.bind(new java.net.InetSocketAddress(PORT));
            socket = server;
            while (socket != null) {
                Socket client = server.accept();
                client.setSoTimeout(30_000);
                requests.execute(() -> serve(client));
            }
        } catch (IOException e) {
            if (socket != null) Log.w(TAG, "upload server stopped: " + e);
        }
    }

    private void serve(Socket client) {
        try (Socket open = client) {
            InputStream in = open.getInputStream();
            OutputStream out = open.getOutputStream();
            Map<String, String> headers = new HashMap<>();
            String requestLine = readHeaders(in, headers);
            if (requestLine == null) {
                text(out, 400, "Bad request");
                return;
            }
            String[] parts = requestLine.split(" ");
            if (parts.length != 3) {
                text(out, 400, "Bad request");
                return;
            }
            route(parts[0], parts[1], headers, in, out);
        } catch (Exception e) {
            Log.w(TAG, "request failed: " + e);
        }
    }

    private void route(String method, String target, Map<String, String> headers, InputStream in, OutputStream out)
            throws Exception {
        int query = target.indexOf('?');
        String path = query < 0 ? target : target.substring(0, query);
        Map<String, String> params = query < 0 ? Collections.emptyMap() : params(target.substring(query + 1));

        if (method.equals("GET") && path.equals("/")) {
            page(out);
            return;
        }
        boolean isPost = method.equals("POST");
        // A web page elsewhere cannot set this header on a request without asking first, and nothing here says yes.
        if (isPost && !"tv".equals(headers.get("x-requested-with"))) {
            text(out, 403, "Forbidden");
            return;
        }
        if (isPost && path.equals("/api/login")) {
            login(headers, in, out);
            return;
        }
        if (!signedIn(headers)) {
            text(out, 401, "Enter the PIN");
            return;
        }
        if (method.equals("GET") && path.equals("/api/state")) {
            json(out, 200, state());
        } else if (method.equals("GET") && path.startsWith("/img/")) {
            image(out, path.substring("/img/".length()));
        } else if (isPost && path.equals("/api/wallpapers")) {
            upload(headers, in, out, params.get("name"));
        } else if (isPost && path.equals("/api/delete")) {
            delete(out, params.get("file"));
        } else {
            text(out, 404, "Not found");
        }
    }

    private void page(OutputStream out) throws IOException {
        byte[] body;
        try (InputStream raw = context.getResources().openRawResource(R.raw.upload_page)) {
            ByteArrayOutputStream copy = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = raw.read(buffer)) > 0; ) copy.write(buffer, 0, n);
            body = copy.toByteArray();
        }
        respond(out, 200, "text/html; charset=utf-8", body, "Cache-Control: no-store\r\n"
                + "Content-Security-Policy: default-src 'none'; img-src 'self' blob:; style-src 'unsafe-inline'; "
                + "script-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; form-action 'none'\r\n");
    }

    private void login(Map<String, String> headers, InputStream in, OutputStream out) throws Exception {
        synchronized (this) {
            if (SystemClock.elapsedRealtime() < lockedUntil) {
                text(out, 429, "Too many wrong tries. Wait a minute.");
                return;
            }
        }
        long length = contentLength(headers);
        if (length < 1 || length > 32) {
            text(out, 400, "Bad request");
            return;
        }
        byte[] typed = readExactly(in, (int) length);
        boolean right = MessageDigest.isEqual(typed, pin.getBytes(StandardCharsets.UTF_8));
        synchronized (this) {
            if (!right) {
                if (++failures >= MAX_FAILURES) {
                    failures = 0;
                    lockedUntil = SystemClock.elapsedRealtime() + LOCK_MS;
                }
                text(out, 401, "Wrong PIN");
                return;
            }
            failures = 0;
        }
        respond(out, 200, "text/plain; charset=utf-8", "OK".getBytes(StandardCharsets.UTF_8),
                "Set-Cookie: sid=" + session + "; Max-Age=2592000; Path=/; HttpOnly; SameSite=Strict\r\n");
    }

    private boolean signedIn(Map<String, String> headers) {
        if (pin.isEmpty()) return true;
        String cookies = headers.get("cookie");
        if (cookies == null) return false;
        for (String cookie : cookies.split(";")) {
            String pair = cookie.trim();
            if (pair.startsWith("sid=") && MessageDigest.isEqual(pair.substring(4).getBytes(StandardCharsets.UTF_8),
                    session.getBytes(StandardCharsets.UTF_8))) {
                return true;
            }
        }
        return false;
    }

    private JSONObject state() throws Exception {
        File folder = wallpapers();
        Map<String, String> names = WallpaperCaptions.read(folder);
        JSONArray list = new JSONArray();
        for (File picture : WallpaperRotation.images(folder)) {
            String name = names.get(picture.getName());
            if (name != null && name.contains(" - ")) name = name.substring(0, name.indexOf(" - ")).trim();
            list.put(new JSONObject()
                    .put("file", picture.getName())
                    .put("name", name == null ? "" : name)
                    .put("own", UploadRules.ownUpload(picture.getName())));
        }
        return new JSONObject()
                .put("name", android.os.Build.MODEL)
                .put("max", UploadRules.MAX_PICTURES)
                .put("port", PORT)
                .put("wallpapers", list);
    }

    private void image(OutputStream out, String file) throws IOException {
        File picture = new File(wallpapers(), file);
        if (!UploadRules.validPicture(file) || !picture.isFile()) {
            text(out, 404, "Not found");
            return;
        }
        String lower = file.toLowerCase(Locale.ROOT);
        String type = lower.endsWith(".png") ? "image/png" : lower.endsWith(".webp") ? "image/webp" : "image/jpeg";
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: " + type + "\r\nContent-Length: " + picture.length()
                + "\r\nCache-Control: private, max-age=3600\r\nX-Content-Type-Options: nosniff\r\n"
                + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        try (InputStream picture_in = new FileInputStream(picture)) {
            byte[] buffer = new byte[16 * 1024];
            for (int n; (n = picture_in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        }
        out.flush();
    }

    private void upload(Map<String, String> headers, InputStream in, OutputStream out, String name) throws Exception {
        long length = contentLength(headers);
        if (length < 1 || length > UploadRules.MAX_BYTES) {
            text(out, 413, "Each picture must be under 10 MB");
            return;
        }
        File folder = wallpapers();
        if (!folder.isDirectory() && !folder.mkdirs()) {
            text(out, 500, "The TV could not open its wallpaper folder");
            return;
        }
        if (folder.getUsableSpace() < length + MIN_FREE_BYTES) {
            text(out, 507, "The TV is out of storage");
            return;
        }
        byte[] unique = new byte[3];
        random.nextBytes(unique);
        String file = UploadRules.fileName(name, hex(unique));
        File partial = new File(folder, "." + file + ".part");
        try {
            if (!receive(in, partial, length)) {
                text(out, 415, "That was not a JPEG picture");
                return;
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(partial.getPath(), bounds);
            if (bounds.outWidth <= 0 || (long) bounds.outWidth * bounds.outHeight > MAX_PIXELS) {
                text(out, 415, "The TV cannot show that picture");
                return;
            }
            synchronized (files) {
                if (WallpaperRotation.images(folder).size() >= UploadRules.MAX_PICTURES) {
                    text(out, 409, "This TV already has " + UploadRules.MAX_PICTURES + " pictures");
                    return;
                }
                if (!partial.renameTo(new File(folder, file))) {
                    text(out, 500, "The TV could not save the picture");
                    return;
                }
                String caption = UploadRules.caption(name);
                if (!caption.isEmpty()) {
                    List<String> lines = captions(folder);
                    lines.add(file + "\t" + caption);
                    writeCaptions(folder, lines);
                }
                homeChanged(null);
            }
            json(out, 201, new JSONObject().put("file", file));
        } finally {
            if (partial.exists() && !partial.delete()) Log.w(TAG, "could not remove " + partial.getName());
        }
    }

    private boolean receive(InputStream in, File target, long length) throws IOException {
        byte[] buffer = new byte[16 * 1024];
        long left = length;
        boolean first = true;
        try (OutputStream file = new FileOutputStream(target)) {
            while (left > 0) {
                int n = in.read(buffer, 0, (int) Math.min(buffer.length, left));
                if (n < 0) throw new IOException("the upload stopped early");
                if (first && !UploadRules.looksLikeJpeg(buffer, n)) return false;
                first = false;
                file.write(buffer, 0, n);
                left -= n;
            }
        }
        return true;
    }

    private void delete(OutputStream out, String file) throws Exception {
        if (!UploadRules.ownUpload(file)) {
            text(out, 403, "Only pictures sent from a phone can be removed here");
            return;
        }
        File folder = wallpapers();
        synchronized (files) {
            File picture = new File(folder, file);
            if (picture.exists() && !picture.delete()) {
                text(out, 500, "The TV could not remove the picture");
                return;
            }
            writeCaptions(folder, UploadRules.withoutCaption(captions(folder), file));
            homeChanged(file);
        }
        json(out, 200, new JSONObject().put("file", file));
    }

    /** Home reads the collection when it builds: this makes it rebuild the next time it comes to the front. */
    private void homeChanged(String removed) {
        SharedPreferences choices = context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor edit = choices.edit()
                .putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1);
        if (removed != null && removed.equals(choices.getString(Config.WALLPAPER_CHOICE_KEY, null))) {
            edit.remove(Config.WALLPAPER_CHOICE_KEY);
        }
        edit.apply();
    }

    private File wallpapers() {
        return new File(Config.dir(context), "wallpapers");
    }

    private static List<String> captions(File folder) throws IOException {
        File file = new File(folder, WallpaperCaptions.FILE_NAME);
        return file.isFile() ? new ArrayList<>(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8))
                : new ArrayList<>();
    }

    private static void writeCaptions(File folder, List<String> lines) throws IOException {
        Files.write(new File(folder, WallpaperCaptions.FILE_NAME).toPath(), lines, StandardCharsets.UTF_8);
    }

    /** The TV's address on the home network, or null without one. */
    static String address() {
        try {
            for (NetworkInterface face : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!face.isUp() || face.isLoopback()) continue;
                for (InetAddress address : Collections.list(face.getInetAddresses())) {
                    if (address instanceof Inet4Address && address.isSiteLocalAddress()) {
                        return address.getHostAddress();
                    }
                }
            }
        } catch (IOException e) {
            Log.w(TAG, "no network address: " + e);
        }
        return null;
    }

    private static String readHeaders(InputStream in, Map<String, String> headers) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int matched = 0;
        while (matched < 4) {
            int b = in.read();
            if (b < 0 || head.size() >= MAX_HEADER) return null;
            head.write(b);
            matched = (b == (matched % 2 == 0 ? '\r' : '\n')) ? matched + 1 : (b == '\r' ? 1 : 0);
        }
        String[] lines = head.toString(StandardCharsets.ISO_8859_1.name()).split("\r\n");
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon > 0) headers.put(lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT),
                    lines[i].substring(colon + 1).trim());
        }
        return lines.length == 0 ? null : lines[0];
    }

    private static long contentLength(Map<String, String> headers) {
        try {
            return Long.parseLong(headers.getOrDefault("content-length", "-1"));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static byte[] readExactly(InputStream in, int length) throws IOException {
        byte[] bytes = new byte[length];
        for (int read = 0; read < length; ) {
            int n = in.read(bytes, read, length - read);
            if (n < 0) throw new IOException("the request stopped early");
            read += n;
        }
        return bytes;
    }

    private static Map<String, String> params(String query) throws IOException {
        Map<String, String> params = new HashMap<>();
        for (String pair : query.split("&")) {
            int equals = pair.indexOf('=');
            if (equals > 0) params.put(pair.substring(0, equals),
                    URLDecoder.decode(pair.substring(equals + 1), "UTF-8"));
        }
        return params;
    }

    private static void json(OutputStream out, int status, JSONObject body) throws IOException {
        respond(out, status, "application/json", body.toString().getBytes(StandardCharsets.UTF_8), "");
    }

    private static void text(OutputStream out, int status, String body) throws IOException {
        respond(out, status, "text/plain; charset=utf-8", body.getBytes(StandardCharsets.UTF_8), "");
    }

    private static void respond(OutputStream out, int status, String type, byte[] body, String extra)
            throws IOException {
        out.write(("HTTP/1.1 " + status + " " + (status < 400 ? "OK" : "Error") + "\r\nContent-Type: " + type
                + "\r\nContent-Length: " + body.length + "\r\nX-Content-Type-Options: nosniff\r\n" + extra
                + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        for (byte b : bytes) text.append(String.format(Locale.ROOT, "%02x", b));
        return text.toString();
    }
}

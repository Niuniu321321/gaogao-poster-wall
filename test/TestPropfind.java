import com.niu.posterwall.Core;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/**
 * Runs the app's exact Core.propfind code against an in-process mock WebDAV server
 * over piped streams (sandbox blocks Java TCP; only the 3-line socket connect differs).
 * Server thread asserts the request line/headers and replies 207 / chunked / redirect / 401.
 */
public class TestPropfind {
    static int pass = 0;
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError("FAIL: " + name);
        pass++; System.out.println("ok - " + name);
    }

    static String xml(String path, String... children) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\"?><D:multistatus xmlns:D=\"DAV:\">");
        sb.append(resp(path + "/", true));
        for (String c : children) sb.append(resp(path + "/" + c, c.endsWith("/")));
        return sb.append("</D:multistatus>").toString();
    }
    static String resp(String href, boolean dir) {
        String enc = Core.encodeUrl(href);
        return "<D:response><D:href>" + enc + "</D:href><D:propstat><D:prop>"
            + (dir ? "<D:resourcetype><D:collection/></D:resourcetype>" : "<D:resourcetype/>")
            + "<D:getlastmodified>Wed, 17 Dec 2026 01:00:00 GMT</D:getlastmodified>"
            + "</D:prop></D:propstat></D:response>";
    }

    static final String GOOD_AUTH = "Basic " + Base64.getEncoder()
            .encodeToString("davuser:testpass".getBytes(StandardCharsets.UTF_8));

    /** One-shot mock server on the other end of the pipes. */
    static Core.SocketOpener mockOpener() {
        return new Core.SocketOpener() {
            public Socket open(String host, int port, boolean tls) throws Exception {
                final PipedInputStream clientIn = new PipedInputStream(65536);
                final PipedOutputStream serverOut = new PipedOutputStream(clientIn);
                final PipedInputStream serverIn = new PipedInputStream(65536);
                final PipedOutputStream clientOut = new PipedOutputStream(serverIn);
                Thread t = new Thread(new Runnable() {
                    public void run() {
                        try { serve(serverIn, serverOut); }
                        catch (Exception e) { System.out.println("mock err: " + e); }
                    }
                });
                t.setDaemon(true); t.start();
                return new Socket() {
                    public InputStream getInputStream() { return clientIn; }
                    public OutputStream getOutputStream() { return clientOut; }
                    public void close() throws IOException { clientOut.close(); clientIn.close(); }
                };
            }
        };
    }

    static void serve(InputStream in, OutputStream out) throws Exception {
        BufferedInputStream bin = new BufferedInputStream(in);
        String reqLine = readLine(bin);
        String auth = null, depth = null; int len = 0; String line;
        while ((line = readLine(bin)) != null && !line.isEmpty()) {
            String low = line.toLowerCase();
            if (low.startsWith("authorization:")) auth = line.substring(14).trim();
            if (low.startsWith("depth:")) depth = line.substring(6).trim();
            if (low.startsWith("content-length:")) len = Integer.parseInt(line.substring(15).trim());
        }
        byte[] body = new byte[len]; int off = 0;
        while (off < len) { int n = bin.read(body, off, len - off); if (n < 0) break; off += n; }
        if (!reqLine.startsWith("PROPFIND ") || !"1".equals(depth))
            throw new AssertionError("bad request: " + reqLine + " depth=" + depth);
        String path = Core.decodePath(reqLine.split(" ")[1]);
        while (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
        if (!GOOD_AUTH.equals(auth)) { reply(out, 401, "Unauthorized", "", false); return; }
        if (path.equals("/dav/redir")) {
            out.write("HTTP/1.1 301 Moved\r\nLocation: /dav/\r\nContent-Length: 0\r\n\r\n"
                    .getBytes(StandardCharsets.UTF_8)); out.flush(); return;
        }
        if (path.equals("/dav")) { reply(out, 207, "Multi-Status", xml("/dav", "电影/"), false); return; }
        if (path.equals("/dav/电影/示例片")) {
            reply(out, 207, "Multi-Status", xml("/dav/电影/示例片", "movie.mp4", "poster.jpg"), true);
            return;
        }
        reply(out, 404, "Not Found", "", false);
    }
    static void reply(OutputStream out, int code, String msg, String body, boolean chunked) throws Exception {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        String head = "HTTP/1.1 " + code + " " + msg + "\r\nContent-Type: application/xml; charset=utf-8\r\n"
            + (chunked ? "Transfer-Encoding: chunked\r\n" : "Content-Length: " + b.length + "\r\n") + "\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));
        if (chunked) {
            for (int i = 0; i < b.length; i += 64) {
                int n = Math.min(64, b.length - i);
                out.write((Integer.toHexString(n) + "\r\n").getBytes(StandardCharsets.UTF_8));
                out.write(b, i, n); out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            out.write("0\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        } else out.write(b);
        out.flush();
    }
    static String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream(); int c;
        while ((c = in.read()) >= 0) { if (c == '\n') break; if (c != '\r') b.write(c); }
        return b.size() == 0 && c < 0 ? null : b.toString("UTF-8");
    }

    public static void main(String[] args) throws Exception {
        String base = "http://127.0.0.1:29798";
        Core.SocketOpener mock = mockOpener();

        Core.HttpResult r = Core.propfind(base + "/dav/", GOOD_AUTH, mock);
        check(r.code == 207, "PROPFIND /dav/ -> 207 (got " + r.code + ")");
        List<Core.Entry> es = Core.parsePropfind(r.body);
        check(es.size() == 2 && es.get(1).isDir && es.get(1).name().equals("电影"),
                "entries parsed incl chinese dir");
        check(Core.isSelfHref(es.get(0).href, base + "/dav"), "self href detected");

        Core.HttpResult r2 = Core.propfind(Core.encodeUrl(base + "/dav/电影/示例片") + "/", GOOD_AUTH, mock);
        check(r2.code == 207, "chunked PROPFIND chinese path -> 207 (got " + r2.code + ")");
        boolean video = false, poster = false;
        for (Core.Entry e : Core.parsePropfind(r2.body)) {
            if (e.name().equals("movie.mp4")) video = true;
            if (e.name().equals("poster.jpg")) poster = true;
        }
        check(video && poster, "chunked body parsed video+poster");

        Core.HttpResult r3 = Core.propfind(base + "/dav/redir", GOOD_AUTH, mock);
        check(r3.code == 207 && Core.parsePropfind(r3.body).size() == 2,
                "redirect -> 207 (got " + r3.code + ")");

        String bad = "Basic " + Base64.getEncoder()
                .encodeToString("davuser:wrong".getBytes(StandardCharsets.UTF_8));
        check(Core.propfind(base + "/dav/", bad, mock).code == 401, "bad auth -> 401");

        System.out.println("ALL " + pass + " PROPFIND CHECKS PASSED");
    }
}

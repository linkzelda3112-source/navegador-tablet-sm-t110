package javax.microedition.io;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

public class Connector {
    public static final int READ = 1, WRITE = 2, READ_WRITE = 3;

    private Connector() {}

    public static Connection open(String name) throws IOException { return open(name, READ_WRITE); }
    public static Connection open(String name, int mode) throws IOException { return open(name, mode, false); }

    public static Connection open(String name, int mode, boolean timeouts) throws IOException {
        if (name == null) throw new IllegalArgumentException("null");
        if (name.startsWith("http://") || name.startsWith("https://")) return new Http(name);
        throw new ConnectionNotFoundException("Protocolo no soportado: " + name);
    }

    public static InputStream openInputStream(String name) throws IOException {
        return ((InputConnection) open(name, READ)).openInputStream();
    }
    public static DataInputStream openDataInputStream(String name) throws IOException {
        return ((InputConnection) open(name, READ)).openDataInputStream();
    }
    public static OutputStream openOutputStream(String name) throws IOException {
        return ((OutputConnection) open(name, WRITE)).openOutputStream();
    }
    public static DataOutputStream openDataOutputStream(String name) throws IOException {
        return ((OutputConnection) open(name, WRITE)).openDataOutputStream();
    }

    private static final class Http implements HttpConnection {
        private final String url;
        private final URL u;
        private HttpURLConnection c;
        private String method = GET;
        private ByteArrayOutputStream body;
        private boolean connected;

        Http(String url) throws IOException {
            this.url = url;
            u = new URL(url);
            c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
        }

        private void connect() throws IOException {
            if (connected) return;
            c.setRequestMethod(method);
            if (body != null) {
                c.setDoOutput(true);
                OutputStream o = c.getOutputStream();
                o.write(body.toByteArray());
                o.close();
            }
            connected = true;
        }

        public String getURL() { return url; }
        public String getProtocol() { return u.getProtocol(); }
        public String getHost() { return u.getHost(); }
        public String getFile() { return u.getPath(); }
        public String getRef() { return u.getRef(); }
        public String getQuery() { return u.getQuery(); }
        public int getPort() { return u.getPort() < 0 ? u.getDefaultPort() : u.getPort(); }
        public String getRequestMethod() { return method; }
        public void setRequestMethod(String m) throws IOException { method = m; }
        public String getRequestProperty(String key) { return c.getRequestProperty(key); }
        public void setRequestProperty(String key, String value) throws IOException { c.setRequestProperty(key, value); }
        public int getResponseCode() throws IOException { connect(); return c.getResponseCode(); }
        public String getResponseMessage() throws IOException { connect(); return c.getResponseMessage(); }
        public long getExpiration() throws IOException { connect(); return c.getExpiration(); }
        public long getDate() throws IOException { connect(); return c.getDate(); }
        public long getLastModified() throws IOException { connect(); return c.getLastModified(); }
        public String getHeaderField(String name) throws IOException { connect(); return c.getHeaderField(name); }
        public String getHeaderField(int n) throws IOException { connect(); return c.getHeaderField(n); }
        public String getHeaderFieldKey(int n) throws IOException { connect(); return c.getHeaderFieldKey(n); }
        public int getHeaderFieldInt(String name, int def) throws IOException { connect(); return c.getHeaderFieldInt(name, def); }
        public long getHeaderFieldDate(String name, long def) throws IOException { connect(); return c.getHeaderFieldDate(name, def); }
        public String getType() { try { connect(); return c.getContentType(); } catch (IOException e) { return null; } }
        public String getEncoding() { try { connect(); return c.getContentEncoding(); } catch (IOException e) { return null; } }
        public long getLength() { try { connect(); return c.getContentLength(); } catch (IOException e) { return -1; } }
        public InputStream openInputStream() throws IOException { connect(); return c.getInputStream(); }
        public DataInputStream openDataInputStream() throws IOException { return new DataInputStream(openInputStream()); }
        public OutputStream openOutputStream() throws IOException {
            if (body == null) body = new ByteArrayOutputStream();
            return body;
        }
        public DataOutputStream openDataOutputStream() throws IOException { return new DataOutputStream(openOutputStream()); }
        public void close() throws IOException { c.disconnect(); }
    }
}

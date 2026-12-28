package com.w1p0nk.archlinuxarm64;

import android.content.Context;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import fi.iki.elonen.NanoHTTPD;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.UUID;

public final class LocalNoVncServer {
    private final Context context;
    private NanoHTTPD httpServer;
    private WebSocketServer webSocketServer;
    private final String websocketPath = "websockify/" + UUID.randomUUID().toString().replace("-", "");

    public LocalNoVncServer(Context context) {
        this.context = context.getApplicationContext();
    }

    public String getWebSocketPath() {
        return websocketPath;
    }

    public void start() throws Exception {
        httpServer = new NanoHTTPD("127.0.0.1", 6081) {
            @Override
            public Response serve(IHTTPSession session) {
                String path = session.getUri();
                if (path == null || path.isEmpty() || "/".equals(path)) path = "/vnc.html";
                if (path.contains("..") || path.startsWith("//")) {
                    return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Forbidden");
                }
                try {
                    InputStream input = context.getAssets().open("novnc" + path);
                    String mime = getMimeTypeForFile(path);
                    if (mime == null) mime = "application/octet-stream";
                    Response response = newChunkedResponse(Response.Status.OK, mime, input);
                    response.addHeader("Cache-Control", "no-cache");
                    response.addHeader("Access-Control-Allow-Origin", "*");
                    return response;
                } catch (FileNotFoundException e) {
                    return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found");
                } catch (IOException e) {
                    return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", e.toString());
                }
            }
        };
        httpServer.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false);

        webSocketServer = new WebSocketServer(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 6080)) {
            private final Map<WebSocket, Socket> peers = new ConcurrentHashMap<>();

            @Override
            public void onOpen(WebSocket connection, ClientHandshake handshake) {
                String resource = handshake.getResourceDescriptor();
                if (resource == null) resource = "";
                int queryIndex = resource.indexOf('?');
                if (queryIndex >= 0) resource = resource.substring(0, queryIndex);
                if (!resource.endsWith("/" + websocketPath)) {
                    connection.close(1008, "Invalid local session token");
                    return;
                }
                try {
                    Socket rfb = new Socket();
                    rfb.connect(new InetSocketAddress("127.0.0.1", 5901), 8000);
                    rfb.setTcpNoDelay(true);
                    peers.put(connection, rfb);
                    Thread reader = new Thread(() -> relayRfbToWebSocket(connection, rfb), "novnc-rfb-reader");
                    reader.setDaemon(true);
                    reader.start();
                } catch (Exception e) {
                    connection.close(1011, "VNC server is not ready: " + e.getMessage());
                }
            }

            @Override
            public void onMessage(WebSocket connection, ByteBuffer message) {
                Socket rfb = peers.get(connection);
                if (rfb == null) {
                    connection.close(1011, "No RFB connection");
                    return;
                }
                try {
                    byte[] bytes = new byte[message.remaining()];
                    message.get(bytes);
                    rfb.getOutputStream().write(bytes);
                    rfb.getOutputStream().flush();
                } catch (Exception e) {
                    connection.close(1011, "RFB write failed");
                    closePeer(connection);
                }
            }

            @Override
            public void onMessage(WebSocket connection, String message) {
                // noVNC uses binary frames for the RFB protocol.
                connection.close(1003, "Binary RFB frames required");
            }

            @Override
            public void onClose(WebSocket connection, int code, String reason, boolean remote) {
                closePeer(connection);
            }

            @Override
            public void onError(WebSocket connection, Exception error) {
                if (connection != null) closePeer(connection);
            }

            @Override
            public void onStart() {}
            
            private void relayRfbToWebSocket(WebSocket connection, Socket rfb) {
                byte[] buffer = new byte[32768];
                try {
                    InputStream input = rfb.getInputStream();
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        byte[] packet = Arrays.copyOf(buffer, count);
                        if (!connection.isOpen()) break;
                        connection.send(ByteBuffer.wrap(packet));
                    }
                } catch (Exception ignored) {
                } finally {
                    connection.close();
                    closePeer(connection);
                }
            }

            private void closePeer(WebSocket connection) {
                Socket socket = peers.remove(connection);
                if (socket != null) {
                    try { socket.close(); } catch (IOException ignored) {}
                }
            }
        };
        webSocketServer.setConnectionLostTimeout(0);
        webSocketServer.start();
    }

    public void stop() {
        if (webSocketServer != null) {
            try { webSocketServer.stop(1000); } catch (Exception ignored) {}
            webSocketServer = null;
        }
        if (httpServer != null) {
            httpServer.stop();
            httpServer = null;
        }
    }
}

package com.w1p0nk.archlinuxarm64;

import android.app.Activity;
import android.os.Bundle;
import android.os.Process;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class DesktopActivity extends Activity {
    private FilePaths paths;
    private TextView status;
    private WebView webView;
    private java.lang.Process xvncProcess;
    private java.lang.Process xfceProcess;
    private LocalNoVncServer localServer;
    private volatile boolean closing = false;
    private final StringBuilder serverLog = new StringBuilder();

    private static final class FilePaths {
        final java.io.File runtime;
        final java.io.File rootfs;
        FilePaths(java.io.File runtime, java.io.File rootfs) {
            this.runtime = runtime;
            this.rootfs = rootfs;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        paths = new FilePaths(new java.io.File(getFilesDir(), "runtime"),
            new java.io.File(getFilesDir(), "rootfs"));
        buildUi();
        startDesktop();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(8, 6, 8, 6);

        Button back = new Button(this);
        back.setText("Terminal");
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(-2, -2));

        TextView title = new TextView(this);
        title.setText("Arch Linux ARM64 • XFCE");
        title.setTextSize(16);
        title.setPadding(12, 0, 8, 0);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        root.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setText("Menyiapkan server desktop...");
        status.setTextSize(12);
        status.setTextIsSelectable(true);
        status.setPadding(12, 4, 12, 6);
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        webView = new WebView(this);
        webView.setVisibility(View.GONE);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                status.setText("Antarmuka noVNC dimuat • menghubungkan desktop XFCE...");
            }
            @Override public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                status.setText("noVNC gagal dimuat: " + description);
            }
        });
        root.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void startDesktop() {
        if (!RootfsInstaller.isInstalled(paths.rootfs) || !DesktopInstaller.isInstalled(paths.rootfs)) {
            status.setText("Rootfs atau paket XFCE belum terpasang. Kembali ke terminal untuk menyelesaikan instalasi.");
            return;
        }

        new Thread(() -> {
            try {
                int width = getResources().getDisplayMetrics().widthPixels;
                int height = getResources().getDisplayMetrics().heightPixels;
                int uid = Process.myUid();
                String xdgRuntime = "/run/user/" + uid;
                Map<String, String> environment = new HashMap<>();
                environment.put("DISPLAY", ":1");
                environment.put("XDG_RUNTIME_DIR", xdgRuntime);
                environment.put("XDG_SESSION_TYPE", "x11");
                environment.put("XDG_CURRENT_DESKTOP", "XFCE");
                environment.put("XDG_DATA_DIRS", "/usr/local/share:/usr/share");
                environment.put("GDK_BACKEND", "x11");
                environment.put("GTK_THEME", "Kali-Dark");

                java.util.List<String> xvncArgs = Arrays.asList(
                    ":1",
                    "-geometry", width + "x" + height,
                    "-depth", "24",
                    "-dpi", "160",
                    "-rfbport", "5901",
                    "-localhost",
                    "-SecurityTypes", "None",
                    "-AlwaysShared",
                    "-nolisten", "tcp",
                    "-pn"
                );
                ProcessBuilder xvncBuilder = GuestRuntime.command(this, paths.runtime, paths.rootfs,
                    "/usr/bin/Xvnc", xvncArgs, false, "arch", "/home/arch",
                    new java.io.File(paths.rootfs, "home/arch"), environment);
                xvncProcess = xvncBuilder.start();
                startOutputReader(xvncProcess, "Xvnc");

                runOnUiThread(() -> status.setText("Menyalakan server X11 (TigerVNC)..."));
                waitForVncPort();

                java.util.List<String> xfceArgs = Arrays.asList("--noprofile", "--norc", "-c",
                    "dbus-run-session -- startxfce4");
                ProcessBuilder xfceBuilder = GuestRuntime.command(this, paths.runtime, paths.rootfs,
                    "/usr/bin/bash", xfceArgs, false, "arch", "/home/arch",
                    new java.io.File(paths.rootfs, "home/arch"), environment);
                xfceProcess = xfceBuilder.start();
                startOutputReader(xfceProcess, "XFCE");

                localServer = new LocalNoVncServer(this);
                localServer.start();
                String url = "http://localhost:6081/vnc.html?host=localhost&port=6080&path="
                    + localServer.getWebSocketPath()
                    + "&autoconnect=true&resize=scale&view_only=false";
                runOnUiThread(() -> {
                    webView.setVisibility(View.VISIBLE);
                    webView.loadUrl(url);
                    status.setText("Menghubungkan tampilan desktop...");
                });
            } catch (Exception e) {
                final String diagnostic;
                synchronized (serverLog) { diagnostic = serverLog.toString(); }
                runOnUiThread(() -> status.setText("Desktop gagal dijalankan: " + e.getMessage()
                    + (diagnostic.isEmpty() ? "" : "\n" + diagnostic)));
            }
        }, "arch-xfce-desktop").start();
    }

    private void waitForVncPort() throws Exception {
        for (int i = 0; i < 80 && !closing; i++) {
            if (xvncProcess != null && !xvncProcess.isAlive()) {
                throw new IllegalStateException("Xvnc berhenti sebelum siap. " + serverLog.toString());
            }
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1", 5901), 500);
                return;
            } catch (Exception ignored) {
                Thread.sleep(250);
            }
        }
        throw new IllegalStateException("Xvnc tidak membuka port lokal 5901.");
    }

    private void startOutputReader(java.lang.Process process, String label) {
        Thread reader = new Thread(() -> {
            try (BufferedReader input = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = input.readLine()) != null) {
                    synchronized (serverLog) {
                        serverLog.append(label).append(": ").append(line).append('\n');
                        if (serverLog.length() > 8000) serverLog.delete(0, serverLog.length() - 6000);
                    }
                }
            } catch (Exception ignored) {}
        }, "arch-" + label.toLowerCase() + "-log");
        reader.setDaemon(true);
        reader.start();
    }

    @Override
    protected void onDestroy() {
        closing = true;
        if (localServer != null) localServer.stop();
        stopProcess(xfceProcess);
        stopProcess(xvncProcess);
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onDestroy();
    }

    private static void stopProcess(java.lang.Process process) {
        if (process == null) return;
        try { process.destroy(); } catch (Exception ignored) {}
        try {
            if (!process.waitFor(1200, java.util.concurrent.TimeUnit.MILLISECONDS)) process.destroyForcibly();
        } catch (Exception ignored) {
            try { process.destroyForcibly(); } catch (Exception ignoredAgain) {}
        }
    }
}

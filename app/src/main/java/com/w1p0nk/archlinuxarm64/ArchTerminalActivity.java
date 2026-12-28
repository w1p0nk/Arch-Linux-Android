package com.w1p0nk.archlinuxarm64;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.system.Os;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;

public final class ArchTerminalActivity extends Activity {
    private File runtimeDir;
    private File rootfsDir;
    private TerminalView terminalView;
    private TerminalSession session;
    private TextView status;
    private boolean starting;
    private int terminalFontSize = 17;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(20, 22, 28));
        getWindow().setNavigationBarColor(Color.rgb(20, 22, 28));
        runtimeDir = new File(getFilesDir(), "runtime");
        rootfsDir = new File(getFilesDir(), "rootfs");
        buildUi();
        prepareRuntime();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(15, 17, 21));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(14, 8, 14, 8);
        bar.setBackgroundColor(Color.rgb(28, 31, 39));
        TextView brand = new TextView(this);
        brand.setText("ARCH LINUX  |  ARM64");
        brand.setTextColor(Color.rgb(225, 228, 235));
        brand.setTextSize(14);
        brand.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        Button keyboard = new Button(this);
        keyboard.setText("⌨");
        keyboard.setTextSize(18);
        keyboard.setMinWidth(48);
        keyboard.setOnClickListener(v -> showKeyboard());
        bar.addView(keyboard, new LinearLayout.LayoutParams(-2, -2));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setText("Menyiapkan sistem Arch...");
        status.setTextColor(Color.rgb(170, 180, 195));
        status.setTextSize(12);
        status.setPadding(14, 7, 14, 7);
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        terminalView = new TerminalView(this, null);
        terminalView.setBackgroundColor(Color.rgb(12, 14, 18));
        terminalView.setTextSize(terminalFontSize);
        terminalView.setFocusable(true);
        terminalView.setFocusableInTouchMode(true);
        terminalView.setKeepScreenOn(true);
        terminalView.setTerminalViewClient(new ViewClient());
        root.addView(terminalView, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout keys = new LinearLayout(this);
        keys.setPadding(3, 3, 3, 3);
        keys.setBackgroundColor(Color.rgb(28, 31, 39));
        addKey(keys, "ESC", "\u001b");
        addKey(keys, "TAB", "\t");
        addKey(keys, "CTRL+C", "\u0003");
        addKey(keys, "↑", "\u001b[A");
        addKey(keys, "↓", "\u001b[B");
        addKey(keys, "←", "\u001b[D");
        addKey(keys, "→", "\u001b[C");
        root.addView(keys, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
    }

    private void addKey(LinearLayout row, String label, String value) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(10);
        button.setPadding(0, 0, 0, 0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setOnClickListener(v -> {
            if (session != null && session.isRunning()) session.write(value);
            terminalView.requestFocus();
        });
        row.addView(button, new LinearLayout.LayoutParams(0, 46, 1));
    }

    private void prepareRuntime() {
        if (starting) return;
        starting = true;
        status.setText("Memeriksa runtime Arch ARM64...");
        new Thread(() -> {
            try {
                File loader = new File(runtimeDir, "glibc/lib/ld-linux-aarch64.so.1");
                File bash = new File(runtimeDir, "bin/bash");
                File preload = new File(runtimeDir, "alr/libalr_preload.so");
                File dlStub = new File(runtimeDir, "glibc/lib/libdl.so.2");
                File marker = new File(runtimeDir, ".complete");
                if (!marker.isFile() || !loader.isFile() || !bash.isFile() || !preload.isFile() || !dlStub.isFile()) extractRuntime();
                if (!loader.isFile() || !bash.isFile() || !preload.isFile() || !dlStub.isFile()) {
                    throw new IllegalStateException("Runtime GLIBC/Bash/path-virtualization tidak lengkap.");
                }
                prepareMinimalRootfs();
                runOnUiThread(this::startShell);
            } catch (Exception e) {
                runOnUiThread(() -> {
                    starting = false;
                    status.setText("Gagal menyiapkan Arch: " + e.getMessage());
                });
            }
        }, "arch-runtime-setup").start();
    }

    private void prepareMinimalRootfs() throws Exception {
        File marker = new File(rootfsDir, ".arch-rootfs-bootstrap");
        if (marker.isFile()) return;
        File bin = new File(rootfsDir, "bin");
        File etc = new File(rootfsDir, "etc");
        File home = new File(rootfsDir, "root");
        File tmp = new File(rootfsDir, "tmp");
        File usrBin = new File(rootfsDir, "usr/bin");
        File usrLib = new File(rootfsDir, "usr/lib");
        File varLib = new File(rootfsDir, "var/lib/pacman");
        File varCache = new File(rootfsDir, "var/cache/pacman/pkg");
        for (File dir : new File[] {bin, etc, home, tmp, usrBin, usrLib, varLib, varCache}) {
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Tidak bisa membuat " + dir);
        }
        File sourceBash = new File(runtimeDir, "bin/bash");
        File targetBash = new File(bin, "bash");
        if (!targetBash.isFile() && !Files.copy(sourceBash.toPath(), targetBash.toPath()).equals(null)) {
            // Files.copy returns the target path; this branch only performs the copy.
        }
        Os.chmod(targetBash.getAbsolutePath(), 0755);
        File osRelease = new File(etc, "os-release");
        try (FileOutputStream out = new FileOutputStream(osRelease)) {
            out.write("NAME=Arch Linux ARM64\\nID=arch\\nPRETTY_NAME=Arch Linux ARM64 bootstrap\\n".getBytes("UTF-8"));
        }
        File passwd = new File(etc, "passwd");
        try (FileOutputStream out = new FileOutputStream(passwd)) {
            out.write("root:x:0:0:root:/root:/bin/bash\\narch:x:0:0:Arch user:/root:/bin/bash\\n".getBytes("UTF-8"));
        }
        try (FileOutputStream out = new FileOutputStream(marker)) {
            out.write("bootstrap-only-not-full-arch-rootfs\\n".getBytes("UTF-8"));
        }
    }

    private void startShell() {
        try {
            File loader = new File(getApplicationInfo().nativeLibraryDir, "libarch_loader.so");
            File libraries = new File(runtimeDir, "glibc/lib");
            File preload = new File(runtimeDir, "alr/libalr_preload.so");
            File bash = new File(rootfsDir, "bin/bash");
            File cwd = new File(rootfsDir, "root");
            if (!loader.isFile() || !preload.isFile() || !bash.isFile()) {
                throw new IllegalStateException("Loader, preload, atau Bash tidak ditemukan.");
            }
            String libpath = new File(rootfsDir, "usr/lib").getAbsolutePath() + ":"
                + new File(rootfsDir, "lib").getAbsolutePath() + ":" + libraries.getAbsolutePath();
            Os.chmod(runtimeDir.getAbsolutePath(), 0700);
            Os.chmod(libraries.getAbsolutePath(), 0700);
            Os.chmod(preload.getAbsolutePath(), 0644);
            Os.chmod(rootfsDir.getAbsolutePath(), 0700);
            Os.chmod(new File(rootfsDir, "bin").getAbsolutePath(), 0700);
            Os.chmod(bash.getAbsolutePath(), 0755);
            Os.chmod(cwd.getAbsolutePath(), 0700);

            String[] args = new String[] {
                loader.getAbsolutePath(), "--library-path", libpath,
                "--inhibit-cache", "--argv0", "/bin/bash",
                "--preload", preload.getAbsolutePath(),
                bash.getAbsolutePath(), "--noprofile", "--norc", "-i"
            };
            String root = rootfsDir.getAbsolutePath();
            String home = "/root";
            String[] env = new String[] {
                "ALR_ROOT=" + root,
                "ALR_LDSO=" + loader.getAbsolutePath(),
                "ALR_LIBPATH=" + libpath,
                "ALR_PRELOAD=" + preload.getAbsolutePath(),
                "ALR_GUEST_EXE=/bin/bash",
                "HOME=" + home,
                "USER=arch",
                "LOGNAME=arch",
                "HOSTNAME=android",
                "SHELL=/bin/bash",
                "PWD=/root",
                "TMPDIR=/tmp",
                "TERM=xterm-256color",
                "LANG=C.UTF-8",
                "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                "PS1=\\[\\e[1;32m\\]arch@android\\[\\e[0m\\]:\\[\\e[1;34m\\]\\w\\[\\e[0m\\]$ "
            };
            session = new TerminalSession(loader.getAbsolutePath(), cwd.getAbsolutePath(), args, env, 2000, new SessionClient());
            terminalView.attachSession(session);
            terminalView.requestFocus();
            status.setText("Arch shell aktif • path virtualization dimuat");
            starting = false;
            showKeyboard();
        } catch (Exception e) {
            starting = false;
            status.setText("Terminal gagal dimulai: " + e);
        }
    }

    private void showKeyboard() {
        terminalView.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(terminalView, InputMethodManager.SHOW_IMPLICIT);
    }

    private void extractRuntime() throws Exception {
        File staging = new File(getFilesDir(), "runtime-staging");
        deleteTree(staging.toPath());
        if (!staging.mkdirs() && !staging.isDirectory()) throw new IllegalStateException("Tidak bisa membuat direktori runtime.");
        byte[] buffer = new byte[32768];
        try (InputStream asset = getResources().openRawResource(com.w1p0nk.archlinuxarm64.R.raw.arch_apk_runtime_full);
             GzipCompressorInputStream gzip = new GzipCompressorInputStream(asset);
             TarArchiveInputStream tar = new TarArchiveInputStream(gzip)) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextTarEntry()) != null) {
                String name = entry.getName();
                Path relative = new File(name).toPath().normalize();
                if (relative.isAbsolute() || relative.startsWith("..")) throw new SecurityException("Path arsip tidak aman: " + name);
                Path destination = staging.toPath().resolve(relative).normalize();
                if (!destination.startsWith(staging.toPath())) throw new SecurityException("Path arsip keluar dari runtime.");
                if (relative.toString().isEmpty()) {
                    if (entry.isDirectory()) continue;
                    throw new SecurityException("Entri root arsip bukan direktori.");
                }
                Path parent = destination.getParent();
                if (parent != null) Files.createDirectories(parent);
                if (parent != null && !parent.toRealPath().startsWith(staging.toPath().toRealPath())) throw new SecurityException("Parent arsip tidak aman: " + name);
                if (entry.isDirectory()) {
                    Files.createDirectories(destination);
                } else if (entry.isSymbolicLink()) {
                    Path link = new File(entry.getLinkName()).toPath();
                    Path target = link.isAbsolute()
                        ? staging.toPath().resolve(link.toString().substring(1)).normalize()
                        : destination.getParent().resolve(link).normalize();
                    if (!target.startsWith(staging.toPath())) throw new SecurityException("Symlink tidak aman: " + name);
                    Files.deleteIfExists(destination);
                    Os.symlink(destination.getParent().relativize(target).toString(), destination.toString());
                } else if (entry.isFile()) {
                    try (FileOutputStream out = new FileOutputStream(destination.toFile())) {
                        int n;
                        while ((n = tar.read(buffer)) != -1) out.write(buffer, 0, n);
                    }
                    Os.chmod(destination.toString(), entry.getMode() & 0777);
                }
            }
        }
        try (FileOutputStream out = new FileOutputStream(new File(staging, ".complete"))) {
            out.write("arch-runtime-ready\n".getBytes("UTF-8"));
        }
        deleteTree(runtimeDir.toPath());
        if (!staging.renameTo(runtimeDir)) throw new IllegalStateException("Tidak bisa mengaktifkan runtime.");
    }

    private final class SessionClient implements TerminalSessionClient {
        @Override public void onTextChanged(TerminalSession changed) { runOnUiThread(() -> terminalView.onScreenUpdated()); }
        @Override public void onTitleChanged(TerminalSession changed) {}
        @Override public void onSessionFinished(TerminalSession finished) { runOnUiThread(() -> status.setText("Shell berhenti. Ketuk Enter untuk membuka sesi baru.")); }
        @Override public void onCopyTextToClipboard(TerminalSession s, String text) {
            ClipboardManager cb = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cb != null) cb.setPrimaryClip(ClipData.newPlainText("terminal", text));
        }
        @Override public void onPasteTextFromClipboard(TerminalSession s) {
            ClipboardManager cb = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cb != null && cb.hasPrimaryClip() && cb.getPrimaryClip().getItemCount() > 0) {
                CharSequence value = cb.getPrimaryClip().getItemAt(0).coerceToText(ArchTerminalActivity.this);
                if (value != null && s != null) s.write(value.toString());
            }
        }
        @Override public void onBell(TerminalSession s) {}
        @Override public void onColorsChanged(TerminalSession s) { runOnUiThread(() -> terminalView.invalidate()); }
        @Override public void onTerminalCursorStateChange(boolean state) {}
        @Override public Integer getTerminalCursorStyle() { return null; }
        @Override public void logError(String tag, String message) {}
        @Override public void logWarn(String tag, String message) {}
        @Override public void logInfo(String tag, String message) {}
        @Override public void logDebug(String tag, String message) {}
        @Override public void logVerbose(String tag, String message) {}
        @Override public void logStackTraceWithMessage(String tag, String message, Exception e) {}
        @Override public void logStackTrace(String tag, Exception e) {}
    }

    private final class ViewClient implements TerminalViewClient {
        @Override public float onScale(float scale) {
            terminalFontSize = Math.max(10, Math.min(32, Math.round(terminalFontSize * scale)));
            terminalView.setTextSize(terminalFontSize);
            return scale;
        }
        @Override public void onSingleTapUp(MotionEvent e) { showKeyboard(); }
        @Override public boolean shouldBackButtonBeMappedToEscape() { return false; }
        @Override public boolean shouldEnforceCharBasedInput() { return true; }
        @Override public boolean shouldUseCtrlSpaceWorkaround() { return false; }
        @Override public boolean isTerminalViewSelected() { return true; }
        @Override public void copyModeChanged(boolean copyMode) {}
        @Override public boolean onKeyDown(int keyCode, KeyEvent e, TerminalSession s) { return false; }
        @Override public boolean onKeyUp(int keyCode, KeyEvent e) { return false; }
        @Override public boolean onLongPress(MotionEvent event) { return false; }
        @Override public boolean readControlKey() { return false; }
        @Override public boolean readAltKey() { return false; }
        @Override public boolean readShiftKey() { return false; }
        @Override public boolean readFnKey() { return false; }
        @Override public boolean onCodePoint(int codePoint, boolean ctrlDown, TerminalSession s) { return false; }
        @Override public void onEmulatorSet() {}
        @Override public void logError(String tag, String message) {}
        @Override public void logWarn(String tag, String message) {}
        @Override public void logInfo(String tag, String message) {}
        @Override public void logDebug(String tag, String message) {}
        @Override public void logVerbose(String tag, String message) {}
        @Override public void logStackTraceWithMessage(String tag, String message, Exception e) {}
        @Override public void logStackTrace(String tag, Exception e) {}
    }

    @Override protected void onDestroy() {
        if (session != null && session.isRunning()) session.finishIfRunning();
        super.onDestroy();
    }

    private static void deleteTree(Path root) throws Exception {
        if (!Files.exists(root)) return;
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws java.io.IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path dir, java.io.IOException error) throws java.io.IOException {
                if (error != null) throw error;
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}

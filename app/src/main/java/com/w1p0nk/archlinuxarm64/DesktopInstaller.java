package com.w1p0nk.archlinuxarm64;

import android.content.Context;
import android.os.Process;
import android.system.Os;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class DesktopInstaller {
    private static final String[] PACKAGES = new String[] {
        "xfce4", "xfce4-goodies", "thunar", "mousepad", "xfce4-terminal",
        "dbus", "tigervnc", "noto-fonts", "ttf-dejavu", "ttf-liberation",
        "ttf-fira-code", "cantarell-fonts", "xcursor-themes", "chromium"
    };

    public interface ProgressListener {
        void onLine(String line);
    }

    private DesktopInstaller() {}

    public static boolean isInstalled(File rootfsDir) {
        return new File(rootfsDir, ".xfce-desktop-ready").isFile();
    }

    public static void install(Context context, File runtimeDir, File rootfsDir,
                               ProgressListener listener) throws Exception {
        if (isInstalled(rootfsDir)) return;

        runShell(context, runtimeDir, rootfsDir, "export BASH_XTRACEFD=2; export PS4='+TRACE pid=$ line=${LINENO}: '; set -x; pacman-key --init", listener);
        runShell(context, runtimeDir, rootfsDir, "pacman-key --populate archlinuxarm", listener);

        StringBuilder install = new StringBuilder("pacman -Syu --noconfirm");
        for (String name : PACKAGES) install.append(' ').append(name);
        runShell(context, runtimeDir, rootfsDir, install.toString(), listener);

        configureDesktopUser(rootfsDir);
        configureXfce(rootfsDir);

        File marker = new File(rootfsDir, ".xfce-desktop-ready");
        try (FileOutputStream out = new FileOutputStream(marker)) {
            out.write("XFCE4 + TigerVNC Xvnc + noVNC ready\n".getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void runShell(Context context, File runtimeDir, File rootfsDir,
                                 String command, ProgressListener listener) throws Exception {
        ProcessBuilder builder = GuestRuntime.command(context, runtimeDir, rootfsDir,
            "/usr/bin/bash",
            Arrays.asList("--noprofile", "--norc", "-c", command),
            true, "root", "/root", new File(rootfsDir, "root"), null);
        builder.redirectErrorStream(true);
        java.lang.Process process = builder.start();
        File logFile = new File(rootfsDir, "var/log/arch-android-desktop-install.log");
        File logParent = logFile.getParentFile();
        if (logParent != null && !logParent.exists()) logParent.mkdirs();

        StringBuilder lastLines = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
             FileOutputStream log = new FileOutputStream(logFile, true)) {
            String header = "\n===== COMMAND START " + System.currentTimeMillis() + " =====\n"
                + "COMMAND=" + command + "\n";
            log.write(header.getBytes(StandardCharsets.UTF_8));
            if (listener != null) listener.onLine("Memulai: " + command);
            String line;
            while ((line = reader.readLine()) != null) {
                log.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                synchronized (lastLines) {
                    lastLines.append(line).append('\n');
                    if (lastLines.length() > 5000) lastLines.delete(0, lastLines.length() - 3000);
                }
                if (listener != null) listener.onLine(line);
            }
        }

        int exit = process.waitFor();
        try (FileOutputStream log = new FileOutputStream(logFile, true)) {
            log.write(("COMMAND_EXIT_CODE=" + exit + "\n===== COMMAND END =====\n")
                .getBytes(StandardCharsets.UTF_8));
        }
        if (listener != null) listener.onLine("Perintah selesai dengan exit code " + exit);
        if (exit != 0) {
            throw new IllegalStateException("Perintah setup desktop gagal (exit " + exit + "). "
                + lastLines.toString());
        }
    }

    private static void configureDesktopUser(File rootfsDir) throws Exception {
        int uid = Process.myUid();
        int gid = Process.myUid();

        File etc = new File(rootfsDir, "etc");
        File passwd = new File(etc, "passwd");
        File group = new File(etc, "group");
        String passwdText = passwd.isFile()
            ? new String(Files.readAllBytes(passwd.toPath()), StandardCharsets.UTF_8) : "";
        String groupText = group.isFile()
            ? new String(Files.readAllBytes(group.toPath()), StandardCharsets.UTF_8) : "";

        StringBuilder cleanedPasswd = new StringBuilder();
        for (String line : passwdText.split("\n")) {
            if (!line.startsWith("arch:") && !line.isEmpty()) cleanedPasswd.append(line).append('\n');
        }
        cleanedPasswd.append("arch:x:").append(uid).append(':').append(gid)
            .append(":Arch Linux Android user:/home/arch:/bin/bash\n");
        Files.write(passwd.toPath(), cleanedPasswd.toString().getBytes(StandardCharsets.UTF_8));

        StringBuilder cleanedGroup = new StringBuilder();
        for (String line : groupText.split("\n")) {
            if (!line.startsWith("arch:") && !line.isEmpty()) cleanedGroup.append(line).append('\n');
        }
        cleanedGroup.append("arch:x:").append(gid).append(":\n");
        Files.write(group.toPath(), cleanedGroup.toString().getBytes(StandardCharsets.UTF_8));

        File home = new File(rootfsDir, "home/arch");
        File runtime = new File(rootfsDir, "run/user/" + uid);
        if (!home.exists() && !home.mkdirs()) throw new IllegalStateException("Tidak bisa membuat /home/arch.");
        if (!runtime.exists() && !runtime.mkdirs()) throw new IllegalStateException("Tidak bisa membuat XDG_RUNTIME_DIR.");
        Os.chmod(home.getAbsolutePath(), 0700);
        Os.chmod(runtime.getAbsolutePath(), 0700);

        File bashrc = new File(home, ".bashrc");
        String shellConfig = bashrc.isFile()
            ? new String(Files.readAllBytes(bashrc.toPath()), StandardCharsets.UTF_8) : "";
        if (!shellConfig.contains("sudo() { ALR_FAKEROOT=1")) {
            shellConfig += "\n# Arch Linux Android: run package administration through the app's fakeroot layer.\n"
                + "sudo() { ALR_FAKEROOT=1 \"$@\"; }\n";
            Files.write(bashrc.toPath(), shellConfig.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void configureXfce(File rootfsDir) throws Exception {
        File config = new File(rootfsDir, "home/arch/.config/xfce4/xfconf/xfce-perchannel-xml");
        if (!config.exists() && !config.mkdirs()) throw new IllegalStateException("Tidak bisa membuat konfigurasi XFCE.");

        String xfwm = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<channel name=\"xfwm4\" version=\"1.0\">\n"
            + " <property name=\"general\" type=\"empty\">\n"
            + "  <property name=\"use_compositing\" type=\"bool\" value=\"false\"/>\n"
            + "  <property name=\"theme\" type=\"string\" value=\"Kali-Dark\"/>\n"
            + " </property>\n</channel>\n";
        String xsettings = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<channel name=\"xsettings\" version=\"1.0\">\n"
            + " <property name=\"Net\" type=\"empty\">\n"
            + "  <property name=\"ThemeName\" type=\"string\" value=\"Kali-Dark\"/>\n"
            + "  <property name=\"IconThemeName\" type=\"string\" value=\"Flat-Remix-Blue-Dark\"/>\n"
            + " </property>\n"
            + " <property name=\"Gtk\" type=\"empty\">\n"
            + "  <property name=\"FontName\" type=\"string\" value=\"Cantarell 10\"/>\n"
            + "  <property name=\"CursorThemeName\" type=\"string\" value=\"Vanilla-DMZ\"/>\n"
            + "  <property name=\"CursorThemeSize\" type=\"int\" value=\"24\"/>\n"
            + " </property>\n</channel>\n";

        Files.write(new File(config, "xfwm4.xml").toPath(), xfwm.getBytes(StandardCharsets.UTF_8));
        Files.write(new File(config, "xsettings.xml").toPath(), xsettings.getBytes(StandardCharsets.UTF_8));

        File gtkConfig = new File(rootfsDir, "home/arch/.config/gtk-3.0");
        if (!gtkConfig.exists() && !gtkConfig.mkdirs()) throw new IllegalStateException("Tidak bisa membuat konfigurasi GTK.");
        String gtkSettings = "[Settings]\n"
            + "gtk-theme-name=Kali-Dark\n"
            + "gtk-icon-theme-name=Flat-Remix-Blue-Dark\n"
            + "gtk-font-name=Cantarell 10\n";
        Files.write(new File(gtkConfig, "settings.ini").toPath(), gtkSettings.getBytes(StandardCharsets.UTF_8));

        File terminalConfig = new File(rootfsDir, "home/arch/.config/xfce4/terminal");
        if (!terminalConfig.exists() && !terminalConfig.mkdirs()) throw new IllegalStateException("Tidak bisa membuat konfigurasi terminal XFCE.");
        String terminalSettings = "[Configuration]\n"
            + "MiscAlwaysShowTabs=FALSE\n"
            + "MiscBell=FALSE\n"
            + "MiscCursorShape=TERMINAL_CURSOR_SHAPE_BLOCK\n"
            + "MiscDefaultGeometry=90x26\n"
            + "FontName=Fira Code Medium 11\n"
            + "ScrollingUnlimited=TRUE\n"
            + "ScrollingBar=TERMINAL_SCROLLBAR_NONE\n";
        Files.write(new File(terminalConfig, "terminalrc").toPath(), terminalSettings.getBytes(StandardCharsets.UTF_8));

        File applications = new File(rootfsDir, "home/arch/.local/share/applications");
        if (!applications.exists() && !applications.mkdirs()) throw new IllegalStateException("Tidak bisa membuat menu aplikasi.");
        String chromiumEntry = "[Desktop Entry]\n"
            + "Version=1.0\n"
            + "Type=Application\n"
            + "Name=Chromium Web Browser\n"
            + "Comment=Browse the web\n"
            + "Exec=/usr/bin/chromium --no-sandbox --disable-dev-shm-usage --disable-gpu %U\n"
            + "Icon=chromium\n"
            + "Terminal=false\n"
            + "Categories=Network;WebBrowser;\n"
            + "StartupNotify=true\n";
        Files.write(new File(applications, "chromium.desktop").toPath(), chromiumEntry.getBytes(StandardCharsets.UTF_8));
    }
}

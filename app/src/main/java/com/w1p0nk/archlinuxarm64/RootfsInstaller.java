package com.w1p0nk.archlinuxarm64;

import android.content.Context;
import android.system.Os;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openpgp.PGPCompressedData;
import org.bouncycastle.openpgp.PGPObjectFactory;
import org.bouncycastle.openpgp.PGPPublicKey;
import org.bouncycastle.openpgp.PGPPublicKeyRing;
import org.bouncycastle.openpgp.PGPPublicKeyRingCollection;
import org.bouncycastle.openpgp.PGPSignature;
import org.bouncycastle.openpgp.PGPSignatureList;
import org.bouncycastle.openpgp.PGPUtil;
import org.bouncycastle.openpgp.operator.jcajce.JcaKeyFingerprintCalculator;
import org.bouncycastle.openpgp.operator.jcajce.JcaPGPContentVerifierBuilderProvider;
import org.bouncycastle.util.encoders.Hex;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.security.Security;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class RootfsInstaller {
    private static final String FINGERPRINT = "68B3537F39A313B3E574D06777193F152BDBE6A6";
    private static final String[] ROOTFS_URLS = new String[] {
        "http://os.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz",
        "http://mirror.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz"
    };

    public interface ProgressListener {
        void onProgress(String phase, long completed, long total);
    }

    private static final class InvalidRootfsSignatureException extends SecurityException {
        InvalidRootfsSignatureException(String message) { super(message); }
    }

    private static final class PendingLink {
        final Path destination;
        final Path target;
        PendingLink(Path destination, Path target) {
            this.destination = destination;
            this.target = target;
        }
    }

    private RootfsInstaller() {}

    public static boolean isInstalled(File rootfsDir) {
        return new File(rootfsDir, ".archlinuxarm-complete").isFile();
    }

    public static void install(Context context, File rootfsDir, ProgressListener listener) throws Exception {
        File oldRootfs = new File(context.getFilesDir(), "rootfs-old");
        if (!rootfsDir.exists() && oldRootfs.exists()) oldRootfs.renameTo(rootfsDir);
        if (isInstalled(rootfsDir)) return;

        File downloadDir = new File(context.getFilesDir(), "downloads");
        if (!downloadDir.exists() && !downloadDir.mkdirs()) {
            throw new IllegalStateException("Tidak bisa membuat direktori download.");
        }
        File archive = new File(downloadDir, "ArchLinuxARM-aarch64-latest.tar.gz");
        File signature = new File(downloadDir, "ArchLinuxARM-aarch64-latest.tar.gz.sig");

        boolean verified = false;
        if (archive.isFile() && signature.isFile()) {
            try {
                verifySignature(context, archive, signature);
                verified = true;
            } catch (InvalidRootfsSignatureException invalid) {
                // Keep the downloaded rootfs archive. Only discard the signature
                // so it can be fetched again; never erase a large user download
                // because key loading or signature parsing failed.
                signature.delete();
            }
        }

        if (!verified) {
            Exception last = null;
            for (String baseUrl : ROOTFS_URLS) {
                try {
                    downloadResumable(baseUrl, archive, "Mengunduh Arch Linux ARM64", listener);
                    downloadResumable(baseUrl + ".sig", signature, "Mengunduh tanda tangan resmi", listener);
                } catch (Exception downloadError) {
                    last = downloadError;
                    continue;
                }

                try {
                    verifySignature(context, archive, signature);
                    verified = true;
                    break;
                } catch (InvalidRootfsSignatureException invalidSignature) {
                    last = invalidSignature;
                    // Preserve the archive for diagnosis and retry. Fetch a fresh
                    // detached signature on the next attempt.
                    signature.delete();
                }
            }
            if (!verified) {
                if (last != null) throw last;
                throw new SecurityException("Verifikasi rootfs Arch Linux ARM64 gagal.");
            }
        }

        File staging = new File(context.getFilesDir(), "rootfs-staging");
        deleteTree(staging.toPath());
        if (!staging.mkdirs() && !staging.isDirectory()) {
            throw new IllegalStateException("Tidak bisa membuat staging rootfs.");
        }

        extractRootfs(archive, staging, listener);
        extractThemeAsset(context, staging, listener);
        configureRootfs(staging);
        preserveUserDirectories(rootfsDir, staging);

        File marker = new File(staging, ".archlinuxarm-complete");
        try (FileOutputStream out = new FileOutputStream(marker)) {
            out.write(("Arch Linux ARM64 rootfs verified by OpenPGP\n" + FINGERPRINT + "\n")
                .getBytes(StandardCharsets.UTF_8));
        }

        deleteTree(oldRootfs.toPath());
        if (rootfsDir.exists() && !rootfsDir.renameTo(oldRootfs)) {
            throw new IllegalStateException("Tidak bisa menyimpan rootfs lama dengan aman.");
        }
        if (!staging.renameTo(rootfsDir)) {
            if (oldRootfs.exists()) oldRootfs.renameTo(rootfsDir);
            throw new IllegalStateException("Tidak bisa mengaktifkan rootfs Arch Linux.");
        }
        deleteTree(oldRootfs.toPath());
        archive.delete();
        signature.delete();
    }

    private static void downloadResumable(String url, File destination, String phase,
                                          ProgressListener listener) throws Exception {
        long existing = destination.isFile() ? destination.length() : 0;
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(true);
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(60000);
        connection.setRequestProperty("User-Agent", "Arch-Linux-Android/0.3");
        if (existing > 0) connection.setRequestProperty("Range", "bytes=" + existing + "-");

        try {
            int response = connection.getResponseCode();
            if (response == 416 && existing > 0) return;
            if (response != HttpURLConnection.HTTP_OK && response != HttpURLConnection.HTTP_PARTIAL) {
                throw new IllegalStateException("Server download merespons HTTP " + response);
            }

            boolean append = response == HttpURLConnection.HTTP_PARTIAL;
            if (!append) existing = 0;
            long length = connection.getContentLengthLong();
            long total = length > 0 ? existing + length : -1;
            byte[] buffer = new byte[1024 * 256];
            long completed = existing;
            long lastReport = 0;

            try (InputStream in = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream out = new FileOutputStream(destination, append)) {
                int count;
                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                    completed += count;
                    if (listener != null && (completed - lastReport >= 1024L * 1024L || count == -1)) {
                        listener.onProgress(phase, completed, total);
                        lastReport = completed;
                    }
                }
                out.getFD().sync();
            }
            if (listener != null) listener.onProgress(phase, completed, total);
        } finally {
            connection.disconnect();
        }
    }

    private static void verifySignature(Context context, File archive, File signatureFile) throws Exception {
        if (!archive.isFile() || archive.length() == 0 || !signatureFile.isFile()) {
            throw new SecurityException("Arsip atau tanda tangan rootfs tidak lengkap.");
        }
        if (Security.getProvider("BC") == null) Security.addProvider(new BouncyCastleProvider());

        PGPPublicKeyRingCollection keyRings;
        try (InputStream keyIn = PGPUtil.getDecoderStream(
                context.getAssets().open("linux/archlinuxarm-signing-key.gpg"))) {
            keyRings = new PGPPublicKeyRingCollection(keyIn, new JcaKeyFingerprintCalculator());
        }

        PGPObjectFactory factory;
        try (InputStream sigIn = PGPUtil.getDecoderStream(new FileInputStream(signatureFile))) {
            factory = new PGPObjectFactory(sigIn, new JcaKeyFingerprintCalculator());
            Object packet = factory.nextObject();
            if (packet instanceof PGPCompressedData) {
                PGPCompressedData compressed = (PGPCompressedData) packet;
                factory = new PGPObjectFactory(compressed.getDataStream(), new JcaKeyFingerprintCalculator());
                packet = factory.nextObject();
            }
            if (!(packet instanceof PGPSignatureList)) {
                throw new InvalidRootfsSignatureException("Format tanda tangan PGP tidak dikenal.");
            }

            PGPSignatureList signatures = (PGPSignatureList) packet;
            for (int i = 0; i < signatures.size(); i++) {
                PGPSignature pgpSignature = signatures.get(i);
                PGPPublicKeyRing ring = keyRings.getPublicKeyRing(pgpSignature.getKeyID());
                if (ring == null) continue;

                PGPPublicKey master = ring.getPublicKey();
                String actualFingerprint = Hex.toHexString(master.getFingerprint()).toUpperCase(Locale.US);
                if (!FINGERPRINT.equals(actualFingerprint)) continue;

                PGPPublicKey signingKey = ring.getPublicKey(pgpSignature.getKeyID());
                if (signingKey == null) continue;
                pgpSignature.init(new JcaPGPContentVerifierBuilderProvider().setProvider("BC"), signingKey);

                try (InputStream data = new BufferedInputStream(new FileInputStream(archive))) {
                    byte[] buffer = new byte[1024 * 256];
                    int count;
                    while ((count = data.read(buffer)) != -1) pgpSignature.update(buffer, 0, count);
                }
                if (pgpSignature.verify()) return;
            }
        }
        throw new InvalidRootfsSignatureException("Tanda tangan rootfs tidak valid atau bukan dari Arch Linux ARM.");
    }

    private static void extractThemeAsset(Context context, File staging, ProgressListener listener) throws Exception {
        File themeArchive = new File(context.getFilesDir(), "kali-theme.tar.gz");
        try (InputStream asset = context.getResources().openRawResource(R.raw.kali_theme);
             FileOutputStream out = new FileOutputStream(themeArchive)) {
            byte[] buffer = new byte[65536];
            int count;
            while ((count = asset.read(buffer)) != -1) out.write(buffer, 0, count);
        }
        extractRootfs(themeArchive, staging, listener);
        themeArchive.delete();
    }

    private static void extractRootfs(File archive, File staging, ProgressListener listener) throws Exception {
        byte[] buffer = new byte[1024 * 128];
        List<PendingLink> hardLinks = new ArrayList<>();
        List<Path> directories = new ArrayList<>();
        long extracted = 0;
        long lastReport = 0;

        try (InputStream file = new BufferedInputStream(new FileInputStream(archive));
             GzipCompressorInputStream gzip = new GzipCompressorInputStream(file);
             TarArchiveInputStream tar = new TarArchiveInputStream(gzip)) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextTarEntry()) != null) {
                Path relative = new File(entry.getName()).toPath().normalize();
                if (relative.isAbsolute() || relative.startsWith("..")) {
                    throw new SecurityException("Path rootfs tidak aman: " + entry.getName());
                }
                if (relative.toString().isEmpty()) continue;
                if (isExcluded(relative)) continue;

                Path destination = staging.toPath().resolve(relative).normalize();
                if (!destination.startsWith(staging.toPath())) {
                    throw new SecurityException("Entri rootfs keluar dari direktori tujuan.");
                }
                Path parent = destination.getParent();
                if (parent != null) Files.createDirectories(parent);

                if (entry.isDirectory()) {
                    Files.createDirectories(destination);
                    directories.add(destination);
                } else if (entry.isSymbolicLink()) {
                    createSafeSymlink(staging.toPath(), destination, entry.getLinkName());
                } else if (entry.isLink()) {
                    Path target = normalizeHardLinkTarget(staging.toPath(), entry.getLinkName());
                    hardLinks.add(new PendingLink(destination, target));
                } else if (entry.isFile()) {
                    try (FileOutputStream out = new FileOutputStream(destination.toFile())) {
                        int count;
                        while ((count = tar.read(buffer)) != -1) {
                            out.write(buffer, 0, count);
                            extracted += count;
                        }
                    }
                    Os.chmod(destination.toString(), entry.getMode() & 0777);
                }

                if (listener != null && extracted - lastReport >= 64L * 1024L * 1024L) {
                    listener.onProgress("Mengekstrak filesystem Arch Linux ARM64", extracted, 0);
                    lastReport = extracted;
                }
            }
        }

        List<PendingLink> pendingLinks = new ArrayList<>(hardLinks);
        while (!pendingLinks.isEmpty()) {
            boolean progress = false;
            java.util.Iterator<PendingLink> iterator = pendingLinks.iterator();
            while (iterator.hasNext()) {
                PendingLink link = iterator.next();
                if (!link.target.startsWith(staging.toPath())) {
                    throw new SecurityException("Hardlink rootfs keluar dari rootfs: " + link.target);
                }
                if (!Files.exists(link.target)) continue;
                Files.createDirectories(link.destination.getParent());
                Files.deleteIfExists(link.destination);
                try {
                    Files.createLink(link.destination, link.target);
                } catch (Exception linkError) {
                    Files.copy(link.target, link.destination);
                }
                iterator.remove();
                progress = true;
            }
            if (!progress) {
                throw new IllegalStateException("Hardlink rootfs tidak memiliki target yang diekstrak: "
                    + pendingLinks.get(0).target);
            }
        }

        Collections.sort(directories, Comparator.comparingInt(Path::getNameCount).reversed());
        for (Path directory : directories) {
            // Keep the tree writable by the Android app UID; preserve ordinary rwx bits.
            try { Os.chmod(directory.toString(), 0755); } catch (Exception ignored) {}
        }
        if (listener != null) listener.onProgress("Filesystem Arch Linux ARM64 selesai diekstrak", extracted, 0);
    }

    private static boolean isExcluded(Path relative) {
        String p = relative.toString().replace(File.separatorChar, '/');
        return p.equals("boot") || p.startsWith("boot/")
            || p.equals("dev") || p.startsWith("dev/")
            || p.equals("proc") || p.startsWith("proc/")
            || p.equals("sys") || p.startsWith("sys/")
            || p.equals("usr/lib/modules") || p.startsWith("usr/lib/modules/")
            || p.equals("usr/lib/firmware") || p.startsWith("usr/lib/firmware/")
            || p.equals("var/cache/pacman/pkg") || p.startsWith("var/cache/pacman/pkg/");
    }

    private static void createSafeSymlink(Path root, Path destination, String linkName) throws Exception {
        Path link = new File(linkName).toPath();
        if (link.isAbsolute()) {
            String targetString = link.toString();
            if (targetString.equals("/proc") || targetString.startsWith("/proc/")
                    || targetString.equals("/sys") || targetString.startsWith("/sys/")
                    || targetString.equals("/dev") || targetString.startsWith("/dev/")) {
                Files.deleteIfExists(destination);
                Os.symlink(targetString, destination.toString());
                return;
            }
            link = root.resolve(targetString.substring(1)).normalize();
        } else {
            link = destination.getParent().resolve(link).normalize();
        }
        if (!link.startsWith(root)) throw new SecurityException("Symlink rootfs keluar dari root: " + linkName);
        Path relativeTarget = destination.getParent().relativize(link);
        Files.deleteIfExists(destination);
        Os.symlink(relativeTarget.toString(), destination.toString());
    }

    private static Path normalizeHardLinkTarget(Path root, String name) {
        Path target = new File(name).toPath();
        if (target.isAbsolute()) target = root.resolve(target.toString().substring(1)).normalize();
        else target = root.resolve(target).normalize();
        return target;
    }

    private static void configureRootfs(File rootfs) throws Exception {
        File etc = new File(rootfs, "etc");
        File tmp = new File(rootfs, "tmp");
        File run = new File(rootfs, "run");
        File rootHome = new File(rootfs, "root");
        File varCache = new File(rootfs, "var/cache/pacman/pkg");
        for (File directory : new File[] {etc, tmp, run, rootHome, varCache,
                new File(rootfs, "dev"), new File(rootfs, "proc"), new File(rootfs, "sys")}) {
            if (!directory.exists() && !directory.mkdirs()) {
                throw new IllegalStateException("Tidak bisa membuat direktori " + directory);
            }
        }

        writeText(new File(etc, "resolv.conf"),
            "nameserver 1.1.1.1\nnameserver 8.8.8.8\noptions timeout:2 attempts:2\n");
        writeText(new File(etc, "hostname"), "arch-android\n");
        writeText(new File(etc, "hosts"),
            "127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n");

        File mirrorList = new File(etc, "pacman.d/mirrorlist");
        File mirrorDir = mirrorList.getParentFile();
        if (!mirrorDir.exists() && !mirrorDir.mkdirs()) throw new IllegalStateException("Tidak bisa membuat mirrorlist.");
        writeText(mirrorList, "Server = http://mirror.archlinuxarm.org/$arch/$repo\n");

        File pacmanConf = new File(etc, "pacman.conf");
        if (pacmanConf.isFile()) {
            String conf = new String(Files.readAllBytes(pacmanConf.toPath()), StandardCharsets.UTF_8);
            if (!conf.contains("IgnorePkg = linux-aarch64")) {
                conf = conf.replaceFirst("(?m)^\\[options\\]\\s*$",
                    "[options]\nIgnorePkg = linux-aarch64 linux-aarch64-headers linux-firmware\nNoExtract = boot/* usr/lib/modules/* usr/lib/firmware/*");
                writeText(pacmanConf, conf);
            }
        }

        try { Os.chmod(tmp.getAbsolutePath(), 01777); } catch (Exception ignored) {}
        try { Os.chmod(new File(rootfs, "var/tmp").getAbsolutePath(), 01777); } catch (Exception ignored) {}
        try { Os.chmod(rootHome.getAbsolutePath(), 0700); } catch (Exception ignored) {}
        try { Os.chmod(run.getAbsolutePath(), 0755); } catch (Exception ignored) {}
    }


    private static void writeText(File file, String text) throws Exception {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Tidak bisa membuat " + parent);
        }
        Files.deleteIfExists(file.toPath());
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void preserveUserDirectories(File oldRootfs, File newRootfs) throws Exception {
        if (!oldRootfs.isDirectory()) return;
        copyTreeIfPresent(new File(oldRootfs, "root"), new File(newRootfs, "root"));
        copyTreeIfPresent(new File(oldRootfs, "home"), new File(newRootfs, "home"));
    }

    private static void copyTreeIfPresent(File source, File destination) throws Exception {
        if (!source.exists()) return;
        Files.walkFileTree(source.toPath(), new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, java.nio.file.attribute.BasicFileAttributes attrs)
                    throws java.io.IOException {
                Path target = destination.toPath().resolve(source.toPath().relativize(dir));
                Files.createDirectories(target);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs)
                    throws java.io.IOException {
                Path target = destination.toPath().resolve(source.toPath().relativize(file));
                Files.createDirectories(target.getParent());
                if (Files.isSymbolicLink(file)) {
                    Files.deleteIfExists(target);
                    Files.createSymbolicLink(target, Files.readSymbolicLink(file));
                } else {
                    Files.copy(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.COPY_ATTRIBUTES);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void deleteTree(Path root) throws Exception {
        if (!Files.exists(root)) return;
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs)
                    throws java.io.IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path dir, java.io.IOException error)
                    throws java.io.IOException {
                if (error != null) throw error;
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}

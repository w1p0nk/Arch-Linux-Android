package com.w1p0nk.archlinuxarm64;

import android.app.Activity;
import android.os.Bundle;
import android.system.Os;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.TimeUnit;

public final class MainActivity extends Activity {
    private TextView statusView;
    private TextView outputView;
    private Button testButton;
    private Button bashButton;
    private Button retryButton;
    private File runtimeDir;
    private boolean runtimeReady = false;
    private boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        runtimeDir = new File(getFilesDir(), "runtime");
        buildUi();
        prepareRuntime();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 28, 24, 24);

        TextView title = new TextView(this);
        title.setText("Arch Linux ARM64");
        title.setTextSize(25);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = new TextView(this);
        subtitle.setText("Arch Linux ARM64 runtime test 0.2.12");
        subtitle.setTextSize(14);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 8, 0, 20);
        root.addView(subtitle, new LinearLayout.LayoutParams(-1, -2));

        statusView = new TextView(this);
        statusView.setText("Preparing GLIBC runtime...");
        statusView.setTextSize(16);
        statusView.setPadding(4, 12, 4, 12);
        root.addView(statusView, new LinearLayout.LayoutParams(-1, -2));

        testButton = new Button(this);
        testButton.setText("Run native GLIBC test");
        testButton.setEnabled(false);
        testButton.setOnClickListener(v -> runNativeTest());
        root.addView(testButton, new LinearLayout.LayoutParams(-1, -2));

        bashButton = new Button(this);
        bashButton.setText("Run Arch Bash + Shell Test");
        bashButton.setEnabled(false);
        bashButton.setOnClickListener(v -> runBashTest());
        root.addView(bashButton, new LinearLayout.LayoutParams(-1, -2));

        retryButton = new Button(this);
        retryButton.setText("Retry Runtime Extraction");
        retryButton.setEnabled(false);
        retryButton.setOnClickListener(v -> prepareRuntime());
        root.addView(retryButton, new LinearLayout.LayoutParams(-1, -2));

        TextView outputTitle = new TextView(this);
        outputTitle.setText("Runtime output");
        outputTitle.setTextSize(16);
        outputTitle.setPadding(4, 18, 4, 8);
        root.addView(outputTitle, new LinearLayout.LayoutParams(-1, -2));

        outputView = new TextView(this);
        outputView.setTextIsSelectable(true);
        outputView.setTextSize(13);
        outputView.setPadding(12, 12, 12, 12);
        outputView.setText("Waiting for runtime preparation.");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(outputView);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        setContentView(root);
    }

    private void prepareRuntime() {
        if (busy) return;
        busy = true;
        statusView.setText("Extracting GLIBC 2.44 into app-private storage...");
        outputView.setText("The runtime is stored inside this app. No Termux or proot path is used.");

        new Thread(() -> {
            try {
                File marker = new File(runtimeDir, ".complete");
                File loader = new File(runtimeDir, "glibc/lib/ld-linux-aarch64.so.1");
                File testBinary = new File(runtimeDir, "glibc/bin/glibc_native_test");
                File bashBinary = new File(runtimeDir, "bin/bash");
                File lsBinary = new File(runtimeDir, "bin/ls");
                File libcapLibrary = new File(runtimeDir, "glibc/lib/libcap.so.2");

                // Re-extract when an older app version left an incomplete runtime.
                if (!marker.isFile() || !loader.isFile() || !bashBinary.isFile()
                        || !testBinary.isFile() || !lsBinary.isFile() || !libcapLibrary.isFile()) {
                    extractRuntime();
                }
                if (!loader.isFile() || !bashBinary.isFile() || !testBinary.isFile()
                        || !lsBinary.isFile() || !libcapLibrary.isFile()) {
                    throw new IllegalStateException("Runtime archive is missing the loader, Bash, native test, ls, or libcap.");
                }
                runOnUiThread(() -> {
                    runtimeReady = true;
                    busy = false;
                    statusView.setText("GLIBC 2.44 extracted successfully.");
                    outputView.setText("Runtime location:\n" + runtimeDir.getAbsolutePath()
                        + "\n\nLoader: found\nNative test executable: " + (testBinary.isFile() ? "found" : "missing") + "\n\n"
                        + "Press the button to test execution inside this Android app.");
                    testButton.setEnabled(true);
                    bashButton.setEnabled(true);
                    retryButton.setEnabled(false);
                });
            } catch (Exception e) {
                showError("Runtime extraction failed", e);
            }
        }, "runtime-extractor").start();
    }

    private void extractRuntime() throws Exception {
        File staging = new File(getFilesDir(), "runtime-staging");
        deleteTree(staging.toPath());
        if (!staging.mkdirs() && !staging.isDirectory()) {
            throw new IllegalStateException("Cannot create staging directory.");
        }

        long extractedBytes = 0;
        byte[] buffer = new byte[32768];

        try (InputStream asset = getResources().openRawResource(com.w1p0nk.archlinuxarm64.R.raw.arch_apk_runtime_full);
             GzipCompressorInputStream gzip = new GzipCompressorInputStream(asset);
             TarArchiveInputStream tar = new TarArchiveInputStream(gzip)) {

            TarArchiveEntry entry;
            while ((entry = tar.getNextTarEntry()) != null) {
                String name = entry.getName();
                Path relative = new File(name).toPath().normalize();
                if (relative.isAbsolute() || relative.startsWith("..")) {
                    throw new SecurityException("Unsafe archive path: " + name);
                }

                Path destination = staging.toPath().resolve(relative).normalize();
                if (!destination.startsWith(staging.toPath())) {
                    throw new SecurityException("Archive path escaped runtime directory.");
                }

                // GNU tar created with "-C runtime ." includes a root "." entry.
                // It represents the staging directory itself and has no parent
                // inside the extracted tree, so accept only that directory entry.
                if (relative.toString().isEmpty()) {
                    if (entry.isDirectory()) continue;
                    throw new SecurityException("Unexpected non-directory archive root entry.");
                }

                Path parent = destination.getParent();
                if (parent != null) Files.createDirectories(parent);
                if (parent != null && !parent.toRealPath().startsWith(staging.toPath().toRealPath())) {
                    throw new SecurityException("Archive parent escaped runtime directory: " + name);
                }

                if (entry.isDirectory()) {
                    Files.createDirectories(destination);
                    continue;
                }

                if (entry.isSymbolicLink()) {
                    String linkName = entry.getLinkName();
                    Path linkTarget = new File(linkName).toPath();
                    Path target;
                    if (linkTarget.isAbsolute()) {
                        // Absolute paths in a Linux rootfs are rooted at the
                        // runtime directory, not at Android's filesystem root.
                        target = staging.toPath().resolve(linkTarget.toString().substring(1)).normalize();
                    } else {
                        target = destination.getParent().resolve(linkTarget).normalize();
                    }
                    if (!target.startsWith(staging.toPath())) {
                        throw new SecurityException("Unsafe symbolic link: " + name + " -> " + linkName);
                    }
                    Path relativeTarget = destination.getParent().relativize(target);
                    Files.deleteIfExists(destination);
                    Os.symlink(relativeTarget.toString(), destination.toString());
                    continue;
                }

                if (entry.isFile()) {
                    if (entry.getSize() > 0) {
                        extractedBytes += entry.getSize();
                        if (extractedBytes > 512L * 1024L * 1024L) {
                            throw new IllegalStateException("Runtime archive exceeds 512 MB extraction limit.");
                        }
                    }
                    try (FileOutputStream out = new FileOutputStream(destination.toFile())) {
                        int count;
                        while ((count = tar.read(buffer)) != -1) out.write(buffer, 0, count);
                    }
                    Os.chmod(destination.toString(), entry.getMode() & 0777);
                }
            }
        }

        File marker = new File(staging, ".complete");
        try (FileOutputStream out = new FileOutputStream(marker)) {
            out.write("glibc-2.44-runtime-ready\n".getBytes("UTF-8"));
        }

        deleteTree(runtimeDir.toPath());
        if (!staging.renameTo(runtimeDir)) {
            throw new IllegalStateException("Could not activate extracted runtime.");
        }
    }


    private static void appendFileInfo(StringBuilder log, String label, File file) {
        try {
            android.system.StructStat stat = Os.stat(file.getAbsolutePath());
            log.append(label)
                .append(" path=").append(file.getAbsolutePath())
                .append(" exists=").append(file.exists())
                .append(" canRead=").append(file.canRead())
                .append(" canWrite=").append(file.canWrite())
                .append(" canExecute=").append(file.canExecute())
                .append(" mode=").append(Integer.toOctalString(stat.st_mode & 07777))
                .append(" uid=").append(stat.st_uid)
                .append(" gid=").append(stat.st_gid)
                .append('\n');
        } catch (Exception e) {
            log.append(label).append(" STAT_ERROR=").append(e).append('\n');
        }
    }

    private static void appendMountInfo(StringBuilder log, String path) {
        log.append("APP_SANDBOX_DIAGNOSTICS_BEGIN\n");
        log.append("APP_DATA_DIR=").append(path).append('\n');
        readProcValue(log, "SELINUX_PROCESS_CONTEXT", "/proc/self/attr/current");
        readProcValue(log, "SELINUX_ENFORCE", "/sys/fs/selinux/enforce");
        log.append("DATA_MOUNT_ENTRIES_BEGIN\n");
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new java.io.FileInputStream("/proc/self/mountinfo")))) {
            String line;
            int count = 0;
            while ((line = reader.readLine()) != null) {
                String[] fields = line.split(" ");
                if (fields.length > 5) {
                    String mountPoint = fields[4].replace("\\040", " ");
                    if (mountPoint.equals("/data") || mountPoint.startsWith("/data/")) {
                        log.append(line).append('\n');
                        count++;
                    }
                }
            }
            log.append("DATA_MOUNT_ENTRY_COUNT=").append(count).append('\n');
        } catch (Exception e) {
            log.append("MOUNT_INFO_ERROR=").append(e).append('\n');
        }
        log.append("DATA_MOUNT_ENTRIES_END\n");
        log.append("APP_SANDBOX_DIAGNOSTICS_END\n");
    }

    private static void readProcValue(StringBuilder log, String label, String path) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new java.io.FileInputStream(path)))) {
            log.append(label).append('=').append(reader.readLine()).append('\n');
        } catch (Exception e) {
            log.append(label).append("_UNAVAILABLE=").append(e.getClass().getSimpleName())
                .append(':').append(e.getMessage()).append('\n');
        }
    }

    private void runNativeTest() {
        runRuntimeTest(false);
    }

    private void runBashTest() {
        runRuntimeTest(true);
    }

    private void runRuntimeTest(boolean bashTest) {
        if (!runtimeReady || busy) return;
        busy = true;
        testButton.setEnabled(false);
        bashButton.setEnabled(false);
        statusView.setText(bashTest ? "Running Arch Linux Bash..." : "Running Arch-built ARM64 executable...");
        outputView.setText("Starting GLIBC 2.44 dynamic loader...");

        new Thread(() -> {
            StringBuilder log = new StringBuilder();
            Process process = null;
            try {
                File loader = new File(getApplicationInfo().nativeLibraryDir, "libarch_loader.so");
                File libraries = new File(runtimeDir, "glibc/lib");
                File libraries64 = new File(runtimeDir, "glibc/lib64");
                String glibcLibraryPath = libraries64.getAbsolutePath()
                    + ":" + libraries.getAbsolutePath();
                File binary = new File(runtimeDir, "glibc/bin/glibc_native_test");
                File bashBinary = new File(runtimeDir, "bin/bash");

                // Ensure the extracted ELF files and their parent directories are executable.
                Os.chmod(runtimeDir.getAbsolutePath(), 0700);
                Os.chmod(new File(runtimeDir, "glibc").getAbsolutePath(), 0700);
                Os.chmod(libraries.getAbsolutePath(), 0700);
                Os.chmod(new File(runtimeDir, "bin").getAbsolutePath(), 0700);
                if (!bashTest && binary.isFile()) {
                    Os.chmod(binary.getAbsolutePath(), 0755);
                }
                Os.chmod(bashBinary.getAbsolutePath(), 0755);
                log.append("NATIVE_LIBRARY_DIR=").append(getApplicationInfo().nativeLibraryDir).append((char) 10);
                appendFileInfo(log, "RUNTIME_DIR", runtimeDir);
                appendFileInfo(log, "GLIBC_DIR", new File(runtimeDir, "glibc"));
                appendFileInfo(log, "LIB_DIR", libraries);
                appendFileInfo(log, "BIN_DIR", new File(runtimeDir, "bin"));
                appendFileInfo(log, "LOADER", loader);
                appendFileInfo(log, "TEST_BINARY", binary);
                appendFileInfo(log, "ARCH_BASH", bashBinary);
                appendMountInfo(log, runtimeDir.getAbsolutePath());

                ProcessBuilder builder;
                if (bashTest) {
                    File shellTestFile = new File(runtimeDir, ".arch-shell-test");
                    String shellTestPath = shellTestFile.getAbsolutePath();
                    String shellScript =
                        "set -eu; " +
                        "printf 'ARCH_BASH_OK\\n'; " +
                        "printf 'BASH_VERSION=%s\\n' \"$BASH_VERSION\"; " +
                        "values=(arch arm64 android); [[ \"${values[0]}\" == arch && \"${values[1]}\" == arm64 && \"${values[2]}\" == android ]]; printf 'ARRAY_TEST_OK\\n'; " +
                        "test_fn() { printf function-ok; }; [[ \"$(test_fn)\" == function-ok ]]; printf 'FUNCTION_TEST_OK\\n'; " +
                        "(( 6 * 7 == 42 )); printf 'ARITHMETIC_TEST_OK\\n'; " +
                        "pipeline_result=$(printf 'alpha\\nbeta\\n' | { IFS= read -r first; IFS= read -r second; printf '%s:%s' \"$first\" \"$second\"; }); [[ \"$pipeline_result\" == alpha:beta ]]; printf 'PIPELINE_TEST_OK\\n'; " +
                        "child_result=$(printf child-process-ok); [[ \"$child_result\" == child-process-ok ]]; printf 'SUBSHELL_TEST_OK\\n'; " +
                        "printf 'shell-file-ok\\n' > '" + shellTestPath + "'; IFS= read -r file_value < '" + shellTestPath + "'; [[ \"$file_value\" == shell-file-ok ]]; printf 'FILE_IO_TEST_OK\\n'; " +
                        "[[ -r /proc/self/status ]]; IFS= read -r proc_line < /proc/self/status; [[ -n \"$proc_line\" ]]; printf 'PROCFS_TEST_OK\\n'; " +
                        "cd \"$PWD\"; [[ -n \"$PWD\" ]]; printf 'BUILTIN_CD_TEST_OK\\n'; " +
                        "\"$LOADER\" --library-path \"$LIB_DIR\" --inhibit-cache \"$BIN_DIR/ls\" -l \"$BIN_DIR\"; printf 'LS_OK\\n'; " +
                        "printf 'ARCH_SHELL_SUITE_OK\\n'";
                    builder = new ProcessBuilder(loader.getAbsolutePath(),
                        "--library-path", glibcLibraryPath,
                        "--inhibit-cache",
                        bashBinary.getAbsolutePath(), "-c", shellScript);
                } else {
                    builder = new ProcessBuilder(loader.getAbsolutePath(),
                        "--library-path", glibcLibraryPath,
                        "--inhibit-cache",
                        binary.getAbsolutePath());
                }
                builder.environment().put("GLIBC_TUNABLES", "glibc.pthread.rseq=0");
                builder.environment().put("LD_LIBRARY_PATH", glibcLibraryPath);
                builder.environment().put("LOADER", loader.getAbsolutePath());
                builder.environment().put("LIB_DIR", glibcLibraryPath);
                builder.environment().put("BIN_DIR", new File(runtimeDir, "bin").getAbsolutePath());
                builder.directory(runtimeDir);
                builder.redirectErrorStream(true);
                process = builder.start();

                final Process running = process;
                Thread reader = new Thread(() -> {
                    try (BufferedReader in = new BufferedReader(
                            new InputStreamReader(running.getInputStream()))) {
                        String line;
                        while ((line = in.readLine()) != null) {
                            synchronized (log) { log.append(line).append('\n'); }
                            String snapshot;
                            synchronized (log) { snapshot = log.toString(); }
                            final String shown = snapshot;
                            runOnUiThread(() -> outputView.setText(shown));
                        }
                    } catch (Exception readError) {
                        synchronized (log) {
                            log.append("\n[Output reader] ").append(readError).append('\n');
                        }
                    }
                }, "runtime-output-reader");
                reader.start();

                boolean finished = process.waitFor(20, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    throw new IllegalStateException("Native test timed out after 20 seconds.");
                }
                reader.join(2000);
                int exitCode = process.exitValue();
                new File(runtimeDir, ".arch-shell-test").delete();
                String result = log.toString();
                final String shown = result + "\nEXIT_CODE=" + exitCode;
                runOnUiThread(() -> {
                    busy = false;
                    testButton.setEnabled(true);
                    outputView.setText(shown);
                    if (exitCode == 0 && (bashTest
                            ? result.contains("ARCH_SHELL_SUITE_OK") && result.contains("LS_OK")
                            : result.contains("NATIVE_GLIBC_TEST_OK"))) {
                        statusView.setText(bashTest
                            ? "PASS: Arch Bash and ls ran inside the APK process."
                            : "PASS: GLIBC executable ran inside the APK process.");
                    } else {
                        statusView.setText("Test completed, but runtime execution needs investigation.");
                    }
                    bashButton.setEnabled(true);
                });
            } catch (Exception e) {
                if (process != null) process.destroyForcibly();
                final String diagnostic = log.toString() + "\nEXECUTION_EXCEPTION=" + e
                    + "\nRUNTIME_PATH=" + runtimeDir.getAbsolutePath();
                runOnUiThread(() -> {
                    busy = false;
                    statusView.setText("Native execution failed — diagnostics captured.");
                    outputView.setText(diagnostic);
                    testButton.setEnabled(runtimeReady);
                    bashButton.setEnabled(runtimeReady);
                });
            }
        }, "native-runtime-test").start();
    }

    private void showError(String heading, Exception error) {
        runOnUiThread(() -> {
            busy = false;
            statusView.setText(heading);
            outputView.setText(error.toString());
            testButton.setEnabled(runtimeReady);
            bashButton.setEnabled(runtimeReady);
            retryButton.setEnabled(!runtimeReady);
        });
    }

    private static void deleteTree(Path root) throws Exception {
        if (!Files.exists(root)) return;
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                    throws java.io.IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, java.io.IOException error)
                    throws java.io.IOException {
                if (error != null) throw error;
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}

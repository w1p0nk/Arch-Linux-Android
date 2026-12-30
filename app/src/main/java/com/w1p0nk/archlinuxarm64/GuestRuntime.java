package com.w1p0nk.archlinuxarm64;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class GuestRuntime {
    private GuestRuntime() {}

    public static ProcessBuilder command(Context context, File runtimeDir, File rootfsDir,
                                         String guestExecutable, List<String> arguments,
                                         boolean fakeRoot, String user, String home,
                                         File workingDirectory, Map<String, String> extraEnvironment) {
        File loader = new File(context.getApplicationInfo().nativeLibraryDir, "libarch_loader.so");
        File libraries = new File(runtimeDir, "glibc/lib64");
        File loaderLibraries = new File(runtimeDir, "glibc/lib");
        File preload = new File(runtimeDir, "alr/libalr_preload.so");
        String libpath = libraries.getAbsolutePath() + ":"
            + loaderLibraries.getAbsolutePath() + ":"
            + new File(rootfsDir, "usr/lib").getAbsolutePath() + ":"
            + new File(rootfsDir, "lib").getAbsolutePath();
        File executable = new File(rootfsDir, guestExecutable.startsWith("/")
            ? guestExecutable.substring(1) : guestExecutable);

        if (!loader.isFile() || !preload.isFile() || !executable.isFile()) {
            throw new IllegalStateException("Guest runtime executable tidak ditemukan: " + guestExecutable);
        }

        List<String> command = new ArrayList<>();
        command.add(loader.getAbsolutePath());
        command.add("--library-path");
        command.add(libpath);
        command.add("--inhibit-cache");
        command.add("--argv0");
        command.add(guestExecutable);
        command.add("--preload");
        command.add(preload.getAbsolutePath());
        command.add(executable.getAbsolutePath());
        if (arguments != null) command.addAll(arguments);

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        builder.directory(workingDirectory != null ? workingDirectory : new File(rootfsDir, "root"));

        Map<String, String> env = builder.environment();
        env.clear();
        env.put("ALR_ROOT", rootfsDir.getAbsolutePath());
        env.put("ALR_LDSO", loader.getAbsolutePath());
        env.put("ALR_LIBPATH", libpath);
        env.put("ALR_PRELOAD", preload.getAbsolutePath());
        env.put("ALR_GUEST_EXE", guestExecutable);
        env.put("LD_LIBRARY_PATH", libpath);
        if (fakeRoot) env.put("ALR_FAKEROOT", "1");
        env.put("HOME", home);
        env.put("USER", user);
        env.put("LOGNAME", user);
        env.put("HOSTNAME", "arch-android");
        env.put("SHELL", "/bin/bash");
        env.put("PWD", home);
        env.put("TMPDIR", "/tmp");
        env.put("TERM", "xterm-256color");
        env.put("LANG", "C.UTF-8");
        env.put("LC_ALL", "C.UTF-8");
        env.put("PATH", "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
        if (extraEnvironment != null) env.putAll(extraEnvironment);
        return builder;
    }
}

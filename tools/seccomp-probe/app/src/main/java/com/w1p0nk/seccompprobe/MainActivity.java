package com.w1p0nk.seccompprobe;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ProbeConnection> connections = new ArrayList<>();
    private final String[] states = {
            "Menunggu proses pengujian...",
            "Menunggu proses pengujian...",
            "Menunggu proses pengujian..."
    };
    private TextView output;
    private Button runButton;

    private final Messenger replyMessenger = new Messenger(
            new Handler(Looper.getMainLooper(), message -> {
                int kind = message.arg1;
                if (kind >= 0 && kind < states.length) {
                    states[kind] = message.getData().getString("result", "Hasil kosong");
                    updateOutput();
                    for (ProbeConnection connection : connections) {
                        if (connection.kind == kind) {
                            connection.done = true;
                            safeUnbind(connection);
                        }
                    }
                    enableWhenFinished();
                }
                return true;
            }));

    private final class ProbeConnection implements ServiceConnection {
        final int kind;
        final String label;
        boolean done;
        boolean bound;

        ProbeConnection(int kind, String label) {
            this.kind = kind;
            this.label = label;
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (done) return;
            states[kind] = label + ": proses terpisah aktif; menguji syscall...";
            updateOutput();
            Messenger service = new Messenger(binder);
            Message request = Message.obtain(null, ProbeService.MSG_RUN);
            request.arg1 = kind;
            request.replyTo = replyMessenger;
            try {
                service.send(request);
            } catch (RemoteException e) {
                states[kind] = label + ": gagal mengirim perintah: " + e.getMessage();
                done = true;
                safeUnbind(this);
                updateOutput();
                enableWhenFinished();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            if (!done) {
                states[kind] = label + ": PROSES TERHENTI sebelum memberi hasil. "
                        + "Kemungkinan SIGSYS/seccomp atau crash native.";
                done = true;
                updateOutput();
                enableWhenFinished();
                safeUnbind(this);
            }
        }

        @Override
        public void onBindingDied(ComponentName name) {
            if (!done) {
                states[kind] = label + ": binding proses pengujian terputus.";
                done = true;
                updateOutput();
                enableWhenFinished();
            }
            safeUnbind(this);
        }

        @Override
        public void onNullBinding(ComponentName name) {
            states[kind] = label + ": service tidak tersedia.";
            done = true;
            updateOutput();
            enableWhenFinished();
            safeUnbind(this);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);

        TextView heading = new TextView(this);
        heading.setText("Android seccomp syscall probe\nARM64 • isolated Android processes");
        heading.setTextSize(20);
        heading.setPadding(0, 0, 0, 20);
        root.addView(heading);

        runButton = new Button(this);
        runButton.setText("Jalankan pengujian");
        root.addView(runButton);

        output = new TextView(this);
        output.setTextSize(14);
        output.setTextIsSelectable(true);
        output.setPadding(0, 20, 0, 0);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(output);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        root.setGravity(Gravity.TOP);
        updateOutput();

        runButton.setOnClickListener(v -> startTests());
        startTests();
    }

    private void startTests() {
        runButton.setEnabled(false);
        states[0] = "Menunggu proses pengujian...";
        states[1] = "Menunggu proses pengujian...";
        states[2] = "Menunggu proses pengujian...";
        updateOutput();

        bindProbe(SetRobustListService.class, 0, "set_robust_list");
        bindProbe(GetRobustListService.class, 1, "get_robust_list");
        bindProbe(RseqService.class, 2, "rseq");
    }

    private void bindProbe(Class<?> serviceClass, int kind, String label) {
        ProbeConnection connection = new ProbeConnection(kind, label);
        connections.add(connection);
        Intent intent = new Intent(this, serviceClass);
        connection.bound = bindService(intent, connection, BIND_AUTO_CREATE);
        if (!connection.bound) {
            states[kind] = label + ": gagal memulai proses service.";
            connection.done = true;
            updateOutput();
            enableWhenFinished();
            return;
        }
        handler.postDelayed(() -> {
            if (!connection.done) {
                states[kind] = label + ": TIMEOUT, tidak ada hasil dari proses pengujian.";
                connection.done = true;
                safeUnbind(connection);
                updateOutput();
                enableWhenFinished();
            }
        }, 10000);
    }

    private void safeUnbind(ProbeConnection connection) {
        if (connection.bound) {
            connection.bound = false;
            try {
                unbindService(connection);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void enableWhenFinished() {
        for (ProbeConnection connection : connections) {
            if (!connection.done) return;
        }
        runButton.setEnabled(true);
    }

    private void updateOutput() {
        if (output == null) return;
        output.setText(
                "UID aplikasi: " + android.os.Process.myUid() + "\n"
                + "Setiap syscall berjalan di proses Android terpisah.\n"
                + "Jika satu proses terkena SIGSYS, Activity utama tetap hidup.\n\n"
                + states[0] + "\n\n"
                + states[1] + "\n\n"
                + states[2]);
    }

    @Override
    protected void onDestroy() {
        for (ProbeConnection connection : connections) {
            safeUnbind(connection);
        }
        super.onDestroy();
    }
}

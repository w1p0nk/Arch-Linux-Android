package com.w1p0nk.seccompprobe;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    static {
        System.loadLibrary("seccomp_probe");
    }

    private TextView output;

    private native String runProbe();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);

        TextView heading = new TextView(this);
        heading.setText("Android seccomp syscall probe\nARM64 • isolated child-process tests");
        heading.setTextSize(20);
        heading.setPadding(0, 0, 0, 20);
        root.addView(heading);

        Button run = new Button(this);
        run.setText("Jalankan pengujian");
        root.addView(run);

        output = new TextView(this);
        output.setTextSize(14);
        output.setTextIsSelectable(true);
        output.setPadding(0, 20, 0, 0);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(output);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        run.setOnClickListener(v -> {
            run.setEnabled(false);
            output.setText("Menjalankan pengujian...");
            new Thread(() -> {
                String result = runProbe();
                runOnUiThread(() -> {
                    output.setText(result);
                    run.setEnabled(true);
                });
            }).start();
        });

        setContentView(root);
        root.setGravity(Gravity.TOP);
        output.setText("Tekan tombol untuk menguji syscall.\n"
                + "Setiap syscall dijalankan dalam child process agar SIGSYS "
                + "tidak mematikan Activity utama.");
    }
}

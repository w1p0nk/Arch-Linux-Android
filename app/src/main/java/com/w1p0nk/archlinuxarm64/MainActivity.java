package com.w1p0nk.archlinuxarm64;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView message = new TextView(this);
        message.setText(
            "Arch Linux ARM64\n\n" +
            "Android prototype 0.1.0\n\n" +
            "The app shell is ready.\n" +
            "Linux runtime integration is the next stage."
        );
        message.setTextSize(18);
        message.setGravity(Gravity.CENTER);
        message.setPadding(32, 32, 32, 32);

        setContentView(message);
    }
}

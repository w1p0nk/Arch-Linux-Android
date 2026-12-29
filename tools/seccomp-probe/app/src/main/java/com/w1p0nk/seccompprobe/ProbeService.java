package com.w1p0nk.seccompprobe;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

public abstract class ProbeService extends Service {
    static {
        System.loadLibrary("seccomp_probe");
    }

    static final int MSG_RUN = 1;
    static final int MSG_RESULT = 2;

    protected abstract int probeKind();

    private native String runSyscall(int kind);

    private final Messenger messenger = new Messenger(
            new Handler(Looper.getMainLooper(), message -> {
                if (message.what == MSG_RUN && message.replyTo != null) {
                    String result = runSyscall(probeKind());
                    Message reply = Message.obtain(null, MSG_RESULT);
                    reply.arg1 = probeKind();
                    Bundle data = new Bundle();
                    data.putString("result", result);
                    reply.setData(data);
                    try {
                        message.replyTo.send(reply);
                    } catch (RemoteException ignored) {
                    }
                }
                return true;
            }));

    @Override
    public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }
}

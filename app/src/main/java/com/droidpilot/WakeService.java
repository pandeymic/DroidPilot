package com.droidpilot;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.content.pm.ServiceInfo;

public class WakeService extends Service {
    static WakeService current;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean stopped;
    private volatile int epoch;
    private boolean awake;
    String state = "Loading offline voice…";
    private final Runnable timeout = () -> sleepMode();
    private final BroadcastReceiver lock = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) { halt(); }
    };

    public IBinder onBind(Intent i) { return null; }
    @Override public void onCreate() {
        super.onCreate();
        registerReceiver(lock, new IntentFilter(Intent.ACTION_SCREEN_OFF));
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if (intent == null || "stop".equals(intent.getAction()) || PilotService.live == null) {
            halt();
            return START_NOT_STICKY;
        }
        if (current == this) return START_NOT_STICKY;
        current = this;
        try {
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("voice","Hands-free voice",NotificationManager.IMPORTANCE_LOW));
            notifyState(state);
            new Thread(this::record, "V-offline").start();
        } catch (RuntimeException e) { fail(); }
        return START_NOT_STICKY;
    }

    void notifyState(String message) {
        state = message;
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent stop = PendingIntent.getService(this,1,new Intent(this,WakeService.class).setAction("stop"),flags);
        PendingIntent open = PendingIntent.getActivity(this,2,new Intent(this,MainActivity.class),flags);
        Notification n = new Notification.Builder(this,"voice").setSmallIcon(R.drawable.v_icon)
            .setContentTitle("V  •  Microphone on").setContentText(message).setOngoing(true)
            .setContentIntent(open).setOnlyAlertOnce(true).addAction(0,"Stop listening",stop).build();
        if (Build.VERSION.SDK_INT >= 30) startForeground(71,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        else startForeground(71,n);
    }

    private void record() {
        AudioRecord mic = null;
        try (Voice engine = new Voice(this)) {
            if (stopped) return;
            int min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) throw new IllegalStateException();
            mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));
            mic.startRecording();
            if (mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException();
            main.post(() -> { if (!stopped) sleepMode(); });
            byte[] buffer = new byte[Voice.FRAME_BYTES];
            while (!stopped) {
                int token = epoch;
                int n = mic.read(buffer,0,buffer.length);
                if (n<=0) throw new IllegalStateException();
                if (token != epoch) continue;
                String words = engine.feed(buffer,n,(token & 1)==1,false);
                if (!words.isEmpty()) main.post(() -> { if (!stopped && token==epoch) heard(words); });
            }
        } catch (Exception | LinkageError e) {
            main.post(() -> { if (!stopped) fail(); });
        } finally {
            if (mic!=null) mic.release();
        }
    }

    void heard(String words) {
        PilotService p = PilotService.live;
        if (p == null || getSystemService(KeyguardManager.class).isKeyguardLocked()
                || !getSystemService(PowerManager.class).isInteractive()) { halt(); return; }
        if(p.flow!=null){
            if(words.equals("cancel")||words.equals("stop")||words.equals("stop listening"))p.flow.stop();
            if(words.equals("stop listening"))halt();
            return;
        }
        if (!awake) {
            String tail = Voice.inline(words);
            if ((!Voice.isWake(words) && tail.isEmpty()) || p.expanded) return;
            awake = true;
            epoch++;
            notifyState("Listening for a command");
            if (!tail.isEmpty()) {
                p.voiceCommand(tail);
                if (!awake || stopped) return;
            } else p.voiceCard("Listening…","Try “open settings” or “go home”");
        } else if (words.equals("stop listening") || words.equals("turn off")) {
            halt();
            return;
        } else if (words.equals("cancel") || words.equals("go to sleep") || words.equals("stop")) {
            sleepMode();
            return;
        } else if (!Voice.isWake(words)) {
            p.voiceCommand(words);
        }
        main.removeCallbacks(timeout);
        main.postDelayed(timeout,18000);
    }

    void sleepMode() {
        main.removeCallbacks(timeout);
        if (awake) epoch++;
        awake = false;
        if (PilotService.live!=null) PilotService.live.hideCard();
        if (!stopped) notifyState("Say “Hey V, open Settings”");
    }
    private void fail() {
        android.widget.Toast.makeText(this,"Voice unavailable. Check the microphone and restart V.",1).show();
        halt();
    }
    void halt() {
        if(PilotService.live!=null && PilotService.live.flow!=null) PilotService.live.flow.stop();
        stopped = true;
        sleepMode();
        if (current==this) current=null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    @Override public void onDestroy() {
        stopped=true;
        main.removeCallbacksAndMessages(null);
        if (current==this) { current=null; if (PilotService.live!=null) PilotService.live.hideCard(); }
        unregisterReceiver(lock);
        super.onDestroy();
    }
}

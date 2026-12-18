package com.droidpilot;

import android.content.Context;
import java.io.*;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.json.JSONObject;

final class Voice implements AutoCloseable {
    static final String MODEL = "vosk-model-small-en-us-0.15";
    private final Model model;
    private final Recognizer wake, command;
    private boolean active;

    static synchronized String install(Context context) throws IOException {
        File root = new File(context.getFilesDir(), MODEL);
        File ready = new File(root, ".complete");
        if (!ready.exists()) {
            copy(context, MODEL, root);
            if (!ready.createNewFile()) throw new IOException("Model install failed");
        }
        return root.getAbsolutePath();
    }

    private static void copy(Context c, String name, File file) throws IOException {
        String[] files = c.getAssets().list(name);
        if (files == null) throw new IOException(name);
        if (files.length > 0) {
            if (!file.isDirectory() && !file.mkdirs()) throw new IOException(name);
            for (String child : files) copy(c, name + "/" + child, new File(file, child));
        } else {
            try (InputStream in = c.getAssets().open(name); OutputStream out = new FileOutputStream(file)) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) != -1;) out.write(buf, 0, n);
            }
        }
    }

    Voice(Context c) throws IOException {
        model = new Model(install(c));
        wake = new Recognizer(model, 16000f, "[\"hey v\",\"hey vee\",\"[unk]\"]");
        command = new Recognizer(model, 16000f);
    }

    static boolean isWake(String words) {
        return words.equals("hey v") || words.equals("hey vee");
    }

    String feed(byte[] pcm, int length, boolean listening, boolean finish) throws Exception {
        if (active != listening) {
            wake.reset();
            command.reset();
            active = listening;
        }
        Recognizer decoder = active ? command : wake;
        boolean complete = decoder.acceptWaveForm(pcm, length);
        if (!complete && !finish) return "";
        String json = complete ? decoder.getResult() : decoder.getFinalResult();
        return new JSONObject(json).optString("text").trim();
    }

    public void close() {
        wake.close();
        command.close();
        model.close();
    }
}

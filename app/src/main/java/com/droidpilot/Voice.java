package com.droidpilot;

import android.content.Context;
import java.io.*;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.json.JSONObject;

final class Voice implements AutoCloseable {
    static final int FRAME_BYTES=1280; // 40 ms of 16 kHz mono PCM16
    static final String MODEL = "vosk-model-small-en-us-0.15";
    private final Model model;
    private final Recognizer wake, command, navigation;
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
        // Require a final result even for short commands. Leave more room for
        // natural pauses in dictation than in the two-word wake phrase.
        wake.setEndpointerDelays(5f,0.24f,20f);
        command.setEndpointerDelays(5f,0.42f,30f);
        // Decode short controls separately so names in free dictation do not
        // displace common controls. Keep an unknown token for unrelated speech.
        navigation = new Recognizer(model, 16000f, new org.json.JSONArray(java.util.Arrays.asList(
            "open settings", "open chrome", "open youtube", "open instagram",
            "go home", "go back", "recent apps", "scroll up", "scroll down",
            "cancel", "go to sleep", "stop listening", "turn off", "stop",
            "tap", "click", "type", "[unk]")).toString());
    }

    static boolean isWake(String words) {
        return words.equals("hey v") || words.equals("hey vee");
    }

    String feed(byte[] pcm, int length, boolean listening, boolean finish) throws Exception {
        if (active != listening) {
            wake.reset();
            command.reset();
            navigation.reset();
            active = listening;
        }
        Recognizer decoder = active ? command : wake;
        boolean complete = decoder.acceptWaveForm(pcm, length);
        if (active) navigation.acceptWaveForm(pcm, length);
        if (!complete && !finish) return "";
        String json = complete ? decoder.getResult() : decoder.getFinalResult();
        String free = new JSONObject(json).optString("text").trim();
        if (!active) return free;
        String limited = new JSONObject(navigation.getFinalResult()).optString("text").trim();
        navigation.reset();
        if (free.isEmpty() || free.matches("^(tap|click|type) .*")) return free;
        // Only resolve competing app names when both decoders heard "open".
        if (!(free.endsWith(" settings") && free.split(" ").length>2) && !free.contains(" then ") && !free.contains(" and search ") && free.startsWith("open ") && limited.matches("open (settings|chrome|youtube|instagram)"))
            return limited;
        if (limited.equals("stop listening") && free.startsWith("stop ")) return limited;
        return free;
    }

    public void close() {
        wake.close();
        command.close();
        navigation.close();
        model.close();
    }
}

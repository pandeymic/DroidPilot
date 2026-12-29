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
    // A bounded in-memory utterance lets standby run only the cheap decoder.
    private final byte[] speech = new byte[32000 * 20];
    private int used;
    private boolean overflow;

    static String inline(String words) {
        for (String prefix : new String[]{"hey v ", "hey vee "}) {
            if (words.startsWith(prefix)) {
                String tail = words.substring(prefix.length()).trim();
                if (tail.matches("(open|launch|search|go|scroll|tap|click|type|ask|recent) .+"))
                    return tail;
            }
        }
        return "";
    }

    String wakeDiagnostic="";
    private String standby(String constrained, JSONObject result) throws Exception {
        try {
            wakeDiagnostic="wake tokens="+constrained;
            if (overflow || used == 0) return "";
            if (isWake(constrained)) return constrained;
            if (!constrained.startsWith("hey v ") && !constrained.startsWith("hey vee ")) return "";
            // Only exact, short navigation phrases can use the grammar directly.
            if (inline(constrained).matches("open (settings|chrome|youtube|instagram)|go (home|back)|scroll (up|down)|recent apps"))
                return constrained;
            org.json.JSONArray times=result.optJSONArray("result");
            if(times==null || times.length()<3) return "";
            // Start at the end of the second word. The general recognizer
            // need not agree on the spelling of the name V.
            int offset=(int)(times.getJSONObject(1).getDouble("end")*16000)*2;
            if(offset<0 || offset>=used)return "";
            int remaining=used-offset;
            System.arraycopy(speech,offset,speech,0,remaining);
            command.reset();
            command.acceptWaveForm(speech,remaining);
            String tail=new JSONObject(command.getFinalResult()).optString("text").trim();
            wakeDiagnostic+="; command length="+tail.length();
            String full="hey v "+tail;
            return inline(full).isEmpty() ? "" : full;
        } finally {
            clearSpeech();
        }
    }

    private void clearSpeech() {
        java.util.Arrays.fill(speech, 0, used, (byte)0);
        used = 0;
        overflow = false;
    }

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
        java.util.List<String> phrases=new java.util.ArrayList<>();
        for(String prefix:new String[]{"hey v","hey vee"}){
            phrases.add(prefix);
            for(String phrase:new String[]{"open settings","open chrome","open youtube",
                    "open instagram","go home","go back","scroll up","scroll down",
                    "recent apps","search","tap","type","ask","launch","click"})
                phrases.add(prefix+" "+phrase);
        }
        phrases.add("[unk]");
        wake = new Recognizer(model,16000f,new org.json.JSONArray(phrases).toString());
        wake.setWords(true);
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
            clearSpeech();
            wake.reset();
            command.reset();
            navigation.reset();
            active = listening;
        }
        if (!active) {
            if (length > speech.length - used) overflow = true;
            else if (!overflow) {
                System.arraycopy(pcm, 0, speech, used, length);
                used += length;
            }
        }
        Recognizer decoder = active ? command : wake;
        boolean complete = decoder.acceptWaveForm(pcm, length);
        if (active) navigation.acceptWaveForm(pcm, length);
        if (!complete && !finish) return "";
        String json = active && complete ? decoder.getResult() : decoder.getFinalResult();
        String free = new JSONObject(json).optString("text").trim();
        if (!active) return standby(free,new JSONObject(json));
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
        clearSpeech();
        wake.close();
        command.close();
        navigation.close();
        model.close();
    }
}

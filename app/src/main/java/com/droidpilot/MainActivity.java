package com.droidpilot;
import android.app.Activity; import android.os.Bundle; import android.content.Intent; import android.provider.Settings; import android.widget.*; import android.view.ViewGroup;
public class MainActivity extends Activity {
 static volatile String key="", model="gemini-2.5-flash";
 @Override public void onCreate(Bundle b){ super.onCreate(b); LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setPadding(32,48,32,32); setContentView(l);
 TextView t=new TextView(this); t.setText("DroidPilot AI\n\nEnable the service to show a floating Pilot button. It reads visible text only when you request a plan. AI mode sends that text and your instruction to Google Gemini. Do not use on private or financial screens. Every action requires approval. Goal text and progress are saved locally until cleared. No key is saved."); t.setTextSize(18); l.addView(t);
 EditText k=new EditText(this); k.setHint("Gemini API key (optional)"); k.setInputType(129); k.setText(key); l.addView(k);
 EditText m=new EditText(this); m.setHint("Gemini model ID"); m.setText(model); l.addView(m);
 Button save=new Button(this); save.setText("Apply session settings"); l.addView(save); save.setOnClickListener(v->{key=k.getText().toString().trim(); model=m.getText().toString().trim(); Toast.makeText(this,"Session settings applied",0).show();});
 Button enable=new Button(this); enable.setText("Open Accessibility settings"); l.addView(enable); enable.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
 Button mic=new Button(this); mic.setText("Grant microphone permission"); l.addView(mic); mic.setOnClickListener(v->{if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},42);else Toast.makeText(this,"Microphone permission granted",0).show();});
 Button close=new Button(this); close.setText("Go to home screen"); l.addView(close); close.setOnClickListener(v->startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
 }
}

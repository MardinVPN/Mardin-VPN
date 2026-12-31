package ir.mardin.vpn;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class CrashActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String trace = "";
        try {
            File f = new File(getFilesDir(), "last_crash.txt");
            if (f.exists()) trace = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);
        TextView title = new TextView(this);
        title.setText("Mardin — خطا / Error\nاز این صفحه عکس بگیر و بفرست");
        title.setTextSize(18);
        root.addView(title);
        ScrollView scroll = new ScrollView(this);
        TextView body = new TextView(this);
        body.setText(trace.isEmpty() ? "unknown" : trace);
        body.setTextSize(11);
        body.setTextIsSelectable(true);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        Button close = new Button(this);
        close.setText("بستن / Close");
        close.setOnClickListener(v -> finish());
        root.addView(close);
        setContentView(root);
    }
}

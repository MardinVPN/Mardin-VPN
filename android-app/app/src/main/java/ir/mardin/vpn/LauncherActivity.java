package ir.mardin.vpn;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;

public class LauncherActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        File crash = new File(getFilesDir(), "last_crash.txt");
        String trace = "";
        try {
            if (crash.exists()) {
                byte[] buf = new byte[(int) Math.min(crash.length(), 12000)];
                try (FileInputStream in = new FileInputStream(crash)) {
                    int n = in.read(buf);
                    if (n > 0) trace = new String(buf, 0, n, "UTF-8");
                }
            }
        } catch (Throwable ignored) {}
        if (trace.trim().isEmpty()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(5, 14, 36));
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad * 2, pad, pad * 2);
        TextView title = new TextView(this);
        title.setText("Mardin");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title);
        TextView subtitle = new TextView(this);
        subtitle.setText("یه مشکلی پیش اومد. دوباره ادامه بده؛ اگه باز هم شد، از این صفحه عکس بگیر و بفرست.");
        subtitle.setTextColor(Color.rgb(159, 196, 238));
        subtitle.setTextSize(14);
        subtitle.setPadding(0, pad / 2, 0, pad / 2);
        root.addView(subtitle);
        ScrollView scroll = new ScrollView(this);
        TextView body = new TextView(this);
        body.setText(trace);
        body.setTextColor(Color.rgb(207, 230, 255));
        body.setTextSize(10);
        body.setTextIsSelectable(true);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Button btn = new Button(this);
        btn.setText("ادامه / Continue");
        btn.setTextSize(17);
        btn.setMinHeight((int) (56 * getResources().getDisplayMetrics().density));
        btn.setOnClickListener(v -> {
            crash.delete();
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
        root.addView(btn);
        setContentView(root);
    }
}

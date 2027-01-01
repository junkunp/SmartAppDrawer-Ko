package com.zhao.appdrawer;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuration screen when adding a Category Folder Widget to the home screen.
 */
public class WidgetConfigActivity extends Activity {
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        Intent intent = getIntent();
        if (intent != null) {
            widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }

        ThemeUtils theme = new ThemeUtils(this);
        PrefsStore prefs = new PrefsStore(this);
        AppRepository repo = new AppRepository(this, prefs);

        List<String> cats = new ArrayList<>();
        cats.add(RuleEngine.TAB_COMMON);
        cats.add(RuleEngine.TAB_RECENT);
        cats.add(RuleEngine.TAB_ALL);
        cats.addAll(prefs.getCategoryOrder(repo.getRuleEngine(), null));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.colorBg);
        int pad = theme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                v.setPadding(pad + sys.left, pad + sys.top, pad + sys.right, pad + sys.bottom);
            } else {
                v.setPadding(pad, pad + insets.getSystemWindowInsetTop(), pad, pad + insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        TextView title = new TextView(this);
        title.setText("위젯에 표시할 분류 선택");
        title.setTextSize(20);
        title.setTextColor(theme.colorText);
        title.setPadding(0, 0, 0, theme.dp(this, 12));
        root.addView(title);

        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, cats));
        list.setOnItemClickListener((p, v, pos, id) -> {
            prefs.setWidgetCategory(widgetId, cats.get(pos));
            AppWidgetManager mgr = AppWidgetManager.getInstance(this);
            CategoryWidgetProvider.updateWidget(this, mgr, widgetId);
            Intent result = new Intent();
            result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
            setResult(RESULT_OK, result);
            finish();
        });
        root.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        Button cancel = new Button(this);
        cancel.setText("취소");
        cancel.setOnClickListener(v -> finish());
        root.addView(cancel);

        setContentView(root);
    }
}

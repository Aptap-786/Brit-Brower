package io.orbit.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public final class OrbitActivity extends Activity {
    private static final int BACKGROUND = 0xff0f131c;
    private static final int SURFACE = 0xff181e29;
    private static final int BORDER = 0xff2c3543;
    private static final int TEXT = 0xfff1f4f7;
    private static final int MUTED = 0xffaab4c4;
    private static final int LIME = 0xffc8fb5b;
    private static final int INK = 0xff131d0e;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final String ENGINE_LAUNCHER = "org.chromium.chrome.browser.document.ChromeLauncherActivity";
    private static final String STORE = "https://chromewebstore.google.com/";
    private final Map<String, Drawable.ConstantState> icons = new HashMap<>();
    private EditText address;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BACKGROUND);
        scroll.setFillViewport(true);

        FrameLayout center = new FrameLayout(this);
        scroll.addView(center, new ScrollView.LayoutParams(MATCH, WRAP));
        LinearLayout content = column();
        content.setPadding(dp(22), dp(18), dp(22), dp(28));
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, dp(530));
        center.addView(content, new FrameLayout.LayoutParams(width, WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        content.addView(header(), full(WRAP));
        content.addView(searchArea(), spaced(WRAP, 24));
        content.addView(extensionCard(), spaced(WRAP, 24));
        TextView shortcuts = text("Shortcuts", 19, TEXT, 700);
        shortcuts.setAccessibilityHeading(true);
        content.addView(shortcuts, spaced(WRAP, 24));
        content.addView(shortcuts(), spaced(WRAP, 12));
        content.setFocusableInTouchMode(true);
        content.requestFocus();
        address.setId(0x00b17001);
        setContentView(scroll);
    }

    @SuppressWarnings("deprecation")
    private void configureWindow() {
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        getWindow().getDecorView().setSystemUiVisibility(0);
        if (Build.VERSION.SDK_INT >= 35 && getApplicationInfo().targetSdkVersion >= 35) {
            getWindow().getDecorView().setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets safe = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars()
                                | android.view.WindowInsets.Type.displayCutout()
                                | android.view.WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
        }
    }

    private LinearLayout header() {
        LinearLayout bar = row();
        ImageView logo = icon("planet", 0);
        logo.setBackground(shape(0xff11151e, BORDER, 13));
        logo.setClipToOutline(true);
        bar.addView(logo, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = text("Orbit Browser", 19, TEXT, 700);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, WRAP, 1);
        titleParams.leftMargin = dp(11);
        bar.addView(title, titleParams);
        bar.addView(action("New tab", "globe", false, () -> internal("chrome://newtab/")),
                new LinearLayout.LayoutParams(WRAP, dp(48)));
        return bar;
    }

    private LinearLayout searchArea() {
        LinearLayout area = column();
        area.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff202a2e, SURFACE, 0xff151923}));
        GradientDrawable panel = (GradientDrawable) area.getBackground();
        panel.setCornerRadius(dp(28));
        panel.setStroke(dp(1), BORDER);
        area.setPadding(dp(17), dp(15), dp(17), dp(17));

        LinearLayout top = row();
        TextView heading = text("Search the web", 29, TEXT, 750);
        heading.setAccessibilityHeading(true);
        top.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1));
        ImageView planet = icon("planet", 0);
        planet.setBackground(shape(BACKGROUND, 0, 27));
        planet.setClipToOutline(true);
        top.addView(planet, new LinearLayout.LayoutParams(dp(66), dp(66)));
        area.addView(top, full(WRAP));

        LinearLayout field = row();
        field.setPadding(dp(13), dp(5), dp(5), dp(5));
        field.setBackground(shape(BACKGROUND, BORDER, 17));
        field.addView(icon("search", MUTED), new LinearLayout.LayoutParams(dp(21), dp(21)));

        address = new EditText(this);
        address.setTextColor(TEXT);
        address.setHintTextColor(MUTED);
        address.setHint("Search or enter URL");
        address.setContentDescription("Search or enter URL");
        address.setSingleLine();
        address.setTextSize(16);
        address.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        address.setPadding(dp(9), 0, dp(5), 0);
        address.setBackgroundColor(Color.TRANSPARENT);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        address.setOnEditorActionListener((view, action, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (action != EditorInfo.IME_ACTION_GO && !enter) return false;
            submit();
            return true;
        });
        field.addView(address, new LinearLayout.LayoutParams(0, dp(48), 1));
        FrameLayout go = new FrameLayout(this);
        go.setBackground(ripple(LIME, 0, 13));
        go.setContentDescription("Go");
        go.setFocusable(true);
        go.setOnClickListener(view -> submit());
        go.addView(icon("arrow", INK), new FrameLayout.LayoutParams(dp(23), dp(23), Gravity.CENTER));
        field.addView(go, new LinearLayout.LayoutParams(dp(48), dp(48)));
        area.addView(field, spaced(WRAP, 13));
        return area;
    }

    private LinearLayout extensionCard() {
        LinearLayout card = column();
        card.setBackground(shape(SURFACE, BORDER, 23));
        card.setPadding(dp(16), dp(15), dp(16), dp(15));

        LinearLayout top = row();
        FrameLayout glyph = new FrameLayout(this);
        glyph.setBackground(shape(0xff293820, 0, 14));
        glyph.addView(icon("puzzle", LIME), new FrameLayout.LayoutParams(dp(25), dp(25), Gravity.CENTER));
        top.addView(glyph, new LinearLayout.LayoutParams(dp(49), dp(49)));
        LinearLayout titles = column();
        LinearLayout.LayoutParams titlesParams = new LinearLayout.LayoutParams(0, WRAP, 1);
        titlesParams.leftMargin = dp(12);
        TextView heading = text("Extensions", 20, TEXT, 700);
        heading.setAccessibilityHeading(true);
        titles.addView(heading, full(WRAP));
        titles.addView(text("Use Desktop site in the Web Store to install add-ons.", 13, MUTED, 400), spaced(WRAP, 3));
        top.addView(titles, titlesParams);
        card.addView(top, full(WRAP));

        LinearLayout buttons = row();
        buttons.addView(action("Manage", null, true, () -> internal("chrome://extensions/")),
                new LinearLayout.LayoutParams(0, dp(48), 1));
        LinearLayout.LayoutParams storeParams = new LinearLayout.LayoutParams(0, dp(48), 1);
        storeParams.leftMargin = dp(8);
        buttons.addView(action("Web Store", "external", false, () -> open(STORE, false)), storeParams);
        card.addView(buttons, spaced(WRAP, 13));
        return card;
    }

    private LinearLayout shortcuts() {
        LinearLayout grid = column();
        LinearLayout first = row();
        addShortcut(first, "History", "history", () -> internal("chrome://history/"));
        addShortcut(first, "Bookmarks", "bookmark", () -> internal("chrome-native://bookmarks/"));
        grid.addView(first, full(WRAP));
        LinearLayout second = row();
        addShortcut(second, "Downloads", "download", () -> internal("chrome://downloads/"));
        addShortcut(second, "About Orbit", "globe", this::showAbout);
        grid.addView(second, spaced(WRAP, 8));
        return grid;
    }

    private void addShortcut(LinearLayout parent, String label, String iconName, Runnable callback) {
        LinearLayout button = action(label, iconName, false, callback);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP, 1);
        button.setMinimumHeight(dp(53));
        if (parent.getChildCount() > 0) params.leftMargin = dp(8);
        parent.addView(button, params);
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle("About Orbit")
                .setMessage("Orbit Browser 1.0\nChromium 159.0.8154.58 with the Gemnium extension interface.")
                .setNeutralButton("Licenses", (dialog, choice) -> internal("chrome://credits/"))
                .setPositiveButton("Done", null)
                .show();
    }

    private void submit() {
        String url = Address.resolve(address.getText().toString());
        if (url == null) {
            address.requestFocus();
            return;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(), 0);
        if (open(url, false)) {
            address.setText("");
            address.clearFocus();
        }
    }

    private void internal(String url) {
        open(url, true);
    }

    private boolean open(String url, boolean internal) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.setComponent(new ComponentName(getPackageName(), ENGINE_LAUNCHER));
        if (internal) {
            // Chromium validates this token against one created within the same app.
            // Only fixed internal destinations from this activity use it.
            Intent tokenIntent = new Intent().setComponent(new ComponentName(getPackageName(), "FakeClass"));
            PendingIntent token = PendingIntent.getActivity(this, 0, tokenIntent, PendingIntent.FLAG_IMMUTABLE);
            intent.putExtra("trusted_application_code_extra", token);
        }
        try {
            startActivity(intent);
            return true;
        } catch (android.content.ActivityNotFoundException missingEngine) {
            Toast.makeText(this, "The Chromium engine is available in the integrated Orbit APK.", Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private LinearLayout action(String label, String iconName, boolean emphasized, Runnable callback) {
        LinearLayout button = row();
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(11), dp(5), dp(11), dp(5));
        button.setBackground(emphasized ? ripple(LIME, 0, 13) : ripple(0xff1e2632, BORDER, 13));
        int tint = emphasized ? INK : TEXT;
        if (iconName != null) {
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(18), dp(18));
            iconParams.rightMargin = dp(5);
            button.addView(icon(iconName, tint), iconParams);
        }
        TextView caption = text(label, 13, tint, 650);
        caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        button.addView(caption, new LinearLayout.LayoutParams(WRAP, WRAP));
        button.setContentDescription(label);
        button.setFocusable(true);
        button.setOnClickListener(view -> callback.run());
        return button;
    }

    private ImageView icon(String name, int tint) {
        ImageView view = new ImageView(this);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Drawable.ConstantState state = icons.get(name);
        if (state == null) {
            try (InputStream input = getAssets().open("orbit/" + name + ".png")) {
                Drawable loaded = Drawable.createFromStream(input, name);
                if (loaded != null) {
                    state = loaded.getConstantState();
                    if (state != null) icons.put(name, state);
                }
            } catch (IOException missingIcon) {
                throw new IllegalStateException("Missing Orbit artwork: " + name, missingIcon);
            }
        }
        if (state != null) view.setImageDrawable(state.newDrawable(getResources()).mutate());
        if (tint != 0) view.setImageTintList(ColorStateList.valueOf(tint));
        return view;
    }

    private TextView text(String value, int size, int color, int weight) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), weight, false));
        return view;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams full(int height) {
        return new LinearLayout.LayoutParams(MATCH, height);
    }

    private LinearLayout.LayoutParams spaced(int height, int top) {
        LinearLayout.LayoutParams params = full(height);
        params.topMargin = dp(top);
        return params;
    }

    private GradientDrawable shape(int color, int stroke, int cornerRadius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(cornerRadius));
        if (stroke != 0) background.setStroke(dp(1), stroke);
        return background;
    }

    private RippleDrawable ripple(int color, int stroke, int cornerRadius) {
        return new RippleDrawable(ColorStateList.valueOf(0x30ffffff),
                shape(color, stroke, cornerRadius), null);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

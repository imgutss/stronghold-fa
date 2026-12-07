package org.stronghold.port;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Small themed overlay that finds the extracted err0r.ir "fx" folder, finds every installed
 * Stronghold folder, and installs the full Persian dubbing. Falls back to the system folder
 * picker when something cannot be found automatically.
 */
public class DubbingActivity extends Activity {

    private static final int REQ_SRC = 4101;
    private static final int REQ_GAME = 4102;

    private TextView statusView;
    private ProgressBar bar;
    private Button pickSrc;
    private Button pickGame;
    private Button retry;
    private Button close;

    private File srcDir;
    private Dubbing.DocSrc srcDoc;
    private List<File> games;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            buildUi();
            String mode = getIntent() == null ? null : getIntent().getStringExtra("mode");
            if ("pick".equals(mode)) {
                pickFolder(REQ_SRC);
            } else {
                runAuto();
            }
        } catch (Throwable t) {
            finish();
        }
    }

    // ------------------------------------------------------------------ ui

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xCC000000);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        root.addView(sv);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        int w = getResources().getDisplayMetrics().widthPixels;
        int side = Math.max(Theme.dp(this, 18f), (w - Theme.dp(this, 460f)) / 2);
        outer.setPadding(side, Theme.dp(this, 28f), side, Theme.dp(this, 28f));
        sv.addView(outer, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Context ctx = this;
        LinearLayout card = Theme.card(ctx);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        outer.addView(card);

        TextView title = Theme.text(ctx, "نصب دوبله کامل فارسی", 18f, Theme.TEXT, true);
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        card.addView(title);

        TextView sub = Theme.text(ctx, "بسته صوتی اصلی بازی (err0r.ir)", 12.5f, Theme.MUTED, false);
        sub.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Theme.dp(ctx, 2f);
        sub.setLayoutParams(slp);
        card.addView(sub);

        statusView = Theme.text(ctx, "در حال آماده‌سازی…", 14f, Theme.TEXT, false);
        statusView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        statusView.setMinHeight(Theme.dp(ctx, 64f));
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stp.topMargin = Theme.dp(ctx, 14f);
        statusView.setLayoutParams(stp);
        card.addView(statusView);

        bar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(ctx, 4f));
        blp.topMargin = Theme.dp(ctx, 6f);
        bar.setLayoutParams(blp);
        card.addView(bar);

        pickSrc = fullButton(ctx, "انتخاب دستی پوشه fx", false);
        pickSrc.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickFolder(REQ_SRC);
            }
        });
        card.addView(pickSrc);

        pickGame = fullButton(ctx, "انتخاب دستی پوشه بازی", false);
        pickGame.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickFolder(REQ_GAME);
            }
        });
        card.addView(pickGame);

        retry = fullButton(ctx, "جستجو و نصب خودکار", true);
        retry.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                runAuto();
            }
        });
        card.addView(retry);

        close = fullButton(ctx, "بستن", false);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        card.addView(close);

        TextView hint = Theme.text(ctx,
                "پوشه fx باید از حالت فشرده خارج شده و داخل حافظه گوشی (Download) باشد. رمز فایل: err0r.ir",
                12f, Theme.MUTED, false);
        hint.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Theme.dp(ctx, 12f);
        hint.setLayoutParams(hlp);
        card.addView(hint);

        pickSrc.setVisibility(View.GONE);
        pickGame.setVisibility(View.GONE);
        setContentView(root);
    }

    private Button fullButton(Context ctx, String label, boolean primary) {
        Button b = Theme.button(ctx, label, primary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(ctx, 10f);
        b.setLayoutParams(lp);
        return b;
    }

    private void setBusy(boolean busy, String message) {
        this.busy = busy;
        bar.setVisibility(busy ? View.VISIBLE : View.GONE);
        retry.setEnabled(!busy);
        pickSrc.setEnabled(!busy);
        pickGame.setEnabled(!busy);
        if (message != null) statusView.setText(message);
    }

    private void runOnUi(Runnable r) {
        try {
            runOnUiThread(r);
        } catch (Throwable ignored) {
        }
    }

    private void toast(String msg) {
        try {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ flow

    private void runAuto() {
        pickSrc.setVisibility(View.GONE);
        pickGame.setVisibility(View.GONE);
        setBusy(true, "در حال جستجوی پوشه fx و پوشه بازی…");
        final Context ctx = this;
        new Thread(new Runnable() {
            public void run() {
                List<File> gs = null;
                File src = null;
                String err = null;
                try {
                    gs = Dubbing.findGameDirs(ctx);
                    src = Dubbing.findSourceSpeech(gs);
                } catch (Throwable t) {
                    err = String.valueOf(t);
                }
                final List<File> fgs = gs;
                final File fsrc = src;
                final String ferr = err;
                runOnUi(new Runnable() {
                    public void run() {
                        if (ferr != null) {
                            setBusy(false, "خطا در جستجوی پوشه‌ها: " + ferr);
                            return;
                        }
                        srcDir = fsrc;
                        srcDoc = null;
                        games = fgs;
                        continueInstall();
                    }
                });
            }
        }).start();
    }

    private void continueInstall() {
        if (srcDir == null && srcDoc == null) {
            setBusy(false, "پوشه fx پیدا نشد.\nفایل دانلودشده را استخراج کنید یا پوشه را دستی انتخاب کنید.");
            pickSrc.setVisibility(View.VISIBLE);
            pickGame.setVisibility(View.GONE);
            return;
        }
        if (games == null || games.isEmpty()) {
            setBusy(false, "پوشه بازی پیدا نشد.\nیک‌بار بازی را از لانچر اجرا کنید یا پوشه بازی را دستی انتخاب کنید.");
            pickGame.setVisibility(View.VISIBLE);
            pickSrc.setVisibility(View.GONE);
            return;
        }
        pickSrc.setVisibility(View.GONE);
        pickGame.setVisibility(View.GONE);
        setBusy(true, "در حال نصب دوبله…");
        final Context ctx = this;
        final Dubbing.Progress progress = new Dubbing.Progress() {
            public void onProgress(final String message) {
                runOnUi(new Runnable() {
                    public void run() {
                        statusView.setText(message);
                    }
                });
            }
        };
        new Thread(new Runnable() {
            public void run() {
                int n = 0;
                try {
                    if (srcDir != null) n = Dubbing.install(ctx, srcDir, games, progress);
                    else n = Dubbing.installFromDoc(ctx, srcDoc, games, progress);
                } catch (Throwable ignored) {
                }
                final int total = n;
                runOnUi(new Runnable() {
                    public void run() {
                        finishInstall(total);
                    }
                });
            }
        }).start();
    }

    private void finishInstall(int total) {
        String guard = Dubbing.lastSummary();
        if (total > 0) {
            setBusy(false, "✅ دوبله کامل فارسی نصب شد (" + total + " فایل صوتی).\nصدای «دوبله کامل» فعال شد؛ بازی را اجرا کنید."
                    + (guard.isEmpty() ? "" : "\n" + guard));
            statusView.setTextColor(Theme.GOOD);
        } else {
            setBusy(false, "نصب انجام نشد. مطمئن شوید پوشه fx شامل فایل‌های صوتی بازی است و دوباره تلاش کنید.");
            statusView.setTextColor(Theme.BAD);
        }
    }

    private void pickFolder(int request) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, request);
        } catch (Throwable t) {
            toast("انتخاب پوشه روی این گوشی پشتیبانی نمی‌شود");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        try {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                if (requestCode == REQ_SRC && srcDir == null && srcDoc == null) {
                    setBusy(false, "پوشه‌ای انتخاب نشد. می‌توانید دوباره «جستجو و نصب خودکار» را بزنید.");
                }
                return;
            }
            final Uri tree = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
            if (requestCode == REQ_SRC) {
                setBusy(true, "در حال بررسی پوشه انتخاب‌شده…");
                final Context ctx = this;
                new Thread(new Runnable() {
                    public void run() {
                        Dubbing.DocSrc found = null;
                        List<File> gs = games;
                        try {
                            found = Dubbing.findSpeechDoc(ctx, tree);
                            if (gs == null || gs.isEmpty()) gs = Dubbing.findGameDirs(ctx);
                        } catch (Throwable ignored) {
                        }
                        final Dubbing.DocSrc s = found;
                        final List<File> fgs = gs;
                        runOnUi(new Runnable() {
                            public void run() {
                                if (s == null) {
                                    setBusy(false, "در این پوشه فایل صوتی بازی (.wav) پیدا نشد. پوشه fx یا speech را انتخاب کنید.");
                                    pickSrc.setVisibility(View.VISIBLE);
                                    return;
                                }
                                srcDoc = s;
                                srcDir = null;
                                games = fgs;
                                continueInstall();
                            }
                        });
                    }
                }).start();
            } else if (requestCode == REQ_GAME) {
                File g = Dubbing.treeToFile(tree);
                if (g != null && Dubbing.isGameDir(g)) {
                    games = new ArrayList<File>();
                    games.add(g);
                    continueInstall();
                } else {
                    setBusy(false, "پوشه انتخاب‌شده پوشه بازی نیست. پوشه‌ای را انتخاب کنید که فایل cr.tex و پوشه fx داخل آن باشد.");
                }
            }
        } catch (Throwable t) {
            setBusy(false, "خطا در پردازش پوشه انتخاب‌شده.");
        }
    }
}

package org.stronghold.port;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.Enumeration;
import java.util.Locale;

/**
 * Extra launcher cards (Persian pack + online room helper).
 * Everything is built with the launcher's own Theme helpers so it looks native.
 */
public final class LauncherExtras {

    private static final String PREFS = "stronghold_fa_extras";
    private static final String KEY_TEXT_MODE = "text_mode";
    private static final String KEY_VOICE_MODE = "voice_mode";
    private static final String KEY_MAPS_FA = "maps_fa";
    private static final String KEY_PEER_IP = "last_peer_ip";

    private static final String MODE_FUN = "fun";
    private static final String MODE_FORMAL = "formal";
    private static final String MODE_ENGLISH = "english";

    private static final String VOICE_SCRIBE = "scribe_fa";
    private static final String VOICE_DARINOOS = "darinoos_fa";
    private static final String VOICE_ENGLISH = "english";

    private static final int INSET = 0xFF111921;
    private static final int DIVIDER = 0x1FFFFFFF;

    private static Seg sTextSeg;
    private static Seg sVoiceSeg;
    private static Seg sMapSeg;
    private static TextView sTextStatus;
    private static TextView sVoiceStatus;
    private static TextView sDubStatus;
    private static TextView sMapStatus;
    private static Switch sMapsSwitch;

    private LauncherExtras() {
    }

    public static void attach(final Activity act, final LinearLayout container) {
        if (act == null || container == null) return;
        try {
            SharedPreferences sp = act.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            container.addView(buildPersianCard(act, sp));
            if (FullMap.HOOKED) container.addView(buildMapCard(act, sp));
            container.addView(buildOnlineCard(act, sp));
        } catch (Throwable t) {
            // Extras must never break the launcher.
        }
    }

    /** Called from LauncherActivity.onResume so the cards show the latest state. */
    public static void refresh(Activity act) {
        try {
            if (act == null) return;
            // A game session that ended abnormally is handled once, before anything else.
            String notice = SpeechGuard.check(act);
            if (notice != null) showNotice(act, notice);
            SpeechGuard.prepareAll(act);
        } catch (Throwable ignored) {
        }
        try {
            if (act == null || sVoiceSeg == null || sVoiceSeg.view == null) return;
            if (!sVoiceSeg.view.isAttachedToWindow()) return;
            SharedPreferences sp = act.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String vm = sp.getString(KEY_VOICE_MODE, VOICE_SCRIBE);
            sVoiceSeg.select(vm);
            sVoiceStatus.setText(voiceStatusFor(vm, act));
            if (SpeechGuard.progress(act) >= 0) tickProgress(act);
            sDubStatus.setText(dubStatusFor(sp));
            String tm = sp.getString(KEY_TEXT_MODE, MODE_FUN);
            sTextSeg.select(tm);
            sTextStatus.setText(textStatusFor(tm));
            sMapsSwitch.setChecked(sp.getBoolean(KEY_MAPS_FA, true));
            if (sMapSeg != null && sMapSeg.view != null) {
                sMapSeg.select(String.valueOf(FullMap.level(act)));
                sMapStatus.setText(mapStatusFor(act));
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ card 1

    private static View buildPersianCard(final Activity act, final SharedPreferences sp) {
        final Context ctx = act;
        LinearLayout card = Theme.card(ctx);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        addTitle(card, ctx, "🗂 بسته فارسی و دوبله", "متن، صدا و نقشه‌های بازی در یک جا");

        addSection(card, ctx, "متن بازی");
        sTextSeg = new Seg(ctx,
                new String[]{"خودمونی", "رسمی", "انگلیسی"},
                new String[]{MODE_FUN, MODE_FORMAL, MODE_ENGLISH},
                sp.getString(KEY_TEXT_MODE, MODE_FUN));
        card.addView(sTextSeg.view);
        sTextStatus = addStatus(card, ctx, textStatusFor(sTextSeg.selected));
        sTextSeg.listener = new Seg.Listener() {
            public void onPick(String value) {
                sp.edit().putString(KEY_TEXT_MODE, value).apply();
                sTextStatus.setText(textStatusFor(value));
                toast(ctx, "ذخیره شد ✓");
            }
        };

        addSection(card, ctx, "صدای گوینده");
        sVoiceSeg = new Seg(ctx,
                new String[]{"کاتب فارسی", "دوبله کامل", "انگلیسی"},
                new String[]{VOICE_SCRIBE, VOICE_DARINOOS, VOICE_ENGLISH},
                sp.getString(KEY_VOICE_MODE, VOICE_SCRIBE));
        card.addView(sVoiceSeg.view);
        sVoiceStatus = addStatus(card, ctx, voiceStatusFor(sVoiceSeg.selected, ctx));
        sVoiceSeg.listener = new Seg.Listener() {
            public void onPick(String value) {
                if (VOICE_DARINOOS.equals(value) && !Dubbing.isInstalled(sp)) {
                    sVoiceSeg.select(sp.getString(KEY_VOICE_MODE, VOICE_SCRIBE));
                    openInstaller(act, false);
                    return;
                }
                sp.edit().putString(KEY_VOICE_MODE, value).apply();
                sVoiceStatus.setText(voiceStatusFor(value, ctx));
                toast(ctx, "ذخیره شد ✓");
            }
        };

        addSection(card, ctx, "دوبله کامل (err0r.ir)");
        LinearLayout row = buttonRow(ctx);
        Button install = Theme.button(ctx, "نصب خودکار fx", true);
        install.setLayoutParams(Theme.weight(ctx, 1f, 0));
        install.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openInstaller(act, false);
            }
        });
        Button download = Theme.button(ctx, "دانلود دوبله", false);
        download.setLayoutParams(Theme.weight(ctx, 1f, 8));
        download.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openDownload(ctx);
            }
        });
        row.addView(install);
        row.addView(download);
        card.addView(row);
        sDubStatus = addStatus(card, ctx, dubStatusFor(sp));

        addDivider(card, ctx);
        sMapsSwitch = new Switch(ctx);
        sMapsSwitch.setChecked(sp.getBoolean(KEY_MAPS_FA, true));
        sMapsSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton button, boolean checked) {
                sp.edit().putBoolean(KEY_MAPS_FA, checked).apply();
            }
        });
        card.addView(toggleRow(ctx, sMapsSwitch, "نصب ۳ نقشه چالشی", "دژ الموت · تنگه مرگ · محاصره واحه"));
        return card;
    }

    private static String textStatusFor(String mode) {
        if (MODE_FORMAL.equals(mode)) return "فارسی رسمی و کامل";
        if (MODE_ENGLISH.equals(mode)) return "متن اصلی انگلیسی";
        return "🔥 فارسی خودمونی با کری‌خوانی حاکمان";
    }

    private static String voiceStatusFor(String mode, Context ctx) {
        int pct = SpeechGuard.progress(ctx);
        if (pct >= 0) {
            return "صداهای دوبله با قالب اصلی بازی هم‌سان می‌شوند… " + pct + "٪ — تا تمام نشده بازی را شروع نکنید";
        }
        if (VOICE_DARINOOS.equals(mode)) return "دوبله کامل فارسی (err0r.ir) فعال است — همهٔ صداها هم‌قالب شده‌اند ✓";
        if (VOICE_ENGLISH.equals(mode)) return "صدای اصلی انگلیسی بازی";
        return "۱۰ پیام مهم نبرد با صدای فارسی";
    }

    /** Keeps the "converting…" line counting up while the player stays in the launcher. */
    private static void tickProgress(final Activity act) {
        final TextView label = sVoiceStatus;
        if (act == null || label == null) return;
        label.postDelayed(new Runnable() {
            public void run() {
                try {
                    if (act.isFinishing() || act.isDestroyed()) return;
                    if (label != sVoiceStatus || !label.isAttachedToWindow()) return;
                    int pct = SpeechGuard.progress(act);
                    if (pct < 0) {
                        SharedPreferences sp = act.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                        label.setText(voiceStatusFor(sp.getString(KEY_VOICE_MODE, VOICE_SCRIBE), act));
                        return;
                    }
                    label.setText(voiceStatusFor("", act));
                    label.postDelayed(this, 1500L);
                } catch (Throwable ignored) {
                }
            }
        }, 1500L);
    }

    private static String dubStatusFor(SharedPreferences sp) {
        if (Dubbing.isInstalled(sp)) return "دوبله کامل نصب شده است ✓";
        return "فایل را دانلود و استخراج کنید، بعد «نصب خودکار fx» را بزنید.";
    }

    // ------------------------------------------------------------------ card 1b

    private static View buildMapCard(final Activity act, final SharedPreferences sp) {
        final Context ctx = act;
        LinearLayout card = Theme.card(ctx);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        addTitle(card, ctx, "🗺 دید نقشه", "بخش بزرگ‌تری از نقشه در یک نگاه، بدون چرخاندن");
        addSection(card, ctx, "بزرگ‌نمایی نقشه");
        sMapSeg = new Seg(ctx,
                new String[]{"معمولی", "۱٫۵ برابر", "۲ برابر"},
                new String[]{"0", "1", "2"},
                String.valueOf(FullMap.level(ctx)));
        card.addView(sMapSeg.view);
        sMapStatus = addStatus(card, ctx, mapStatusFor(ctx));
        sMapSeg.listener = new Seg.Listener() {
            public void onPick(String value) {
                int lv = "2".equals(value) ? 2 : "1".equals(value) ? 1 : 0;
                FullMap.choose(ctx, lv);
                sMapStatus.setText(mapStatusFor(ctx));
                toast(ctx, lv == 0 ? "ذخیره شد ✓" : "ذخیره شد ✓ (از اجرای بعدی اعمال می‌شود)");
            }
        };

        TextView guide = Theme.text(ctx,
                "بازی با وضوح داخلی بالاتر اجرا می‌شود، پس تصویر و دکمه‌ها همان اندازه می‌مانند ولی نقشه بیشتری دیده می‌شود. "
                        + "اگر روی این گوشی کند شد، خودکار یک پله پایین می‌آید.",
                12.5f, Theme.MUTED, false);
        guide.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Theme.dp(ctx, 10f);
        guide.setLayoutParams(glp);
        card.addView(guide);
        return card;
    }

    private static String mapStatusFor(Context ctx) {
        int lv = FullMap.level(ctx), user = FullMap.userLevel(ctx);
        String base = lv >= 2 ? "حداکثر دید: حدود ۴ برابر مساحت نقشه در یک نگاه"
                : lv == 1 ? "دید متوسط: حدود ۲٫۲ برابر مساحت نقشه" : "دید معمولی بازی";
        if (user > lv) base += " (به‌خاطر کارایی گوشی خودکار کاهش یافت)";
        return base;
    }

    private static void showNotice(final Activity act, final String message) {
        try {
            final Context ctx = act;
            final Dialog d = new Dialog(act);
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);

            FrameLayout root = new FrameLayout(act);
            int side = Theme.dp(ctx, 16f);
            root.setPadding(side, Theme.dp(ctx, 28f), side, Theme.dp(ctx, 16f));
            ScrollView sv = new ScrollView(act);
            root.addView(sv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout card = Theme.card(ctx);
            card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            sv.addView(card);

            addTitle(card, ctx, "⚠️ بازی در اجرای قبلی بسته شد", "یک اقدام ایمنی خودکار انجام شد");
            TextView body = Theme.text(ctx, message, 14f, Theme.TEXT, false);
            body.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = Theme.dp(ctx, 12f);
            body.setLayoutParams(blp);
            card.addView(body);

            LinearLayout row = buttonRow(ctx);
            Button ok = Theme.button(ctx, "باشه", true);
            ok.setLayoutParams(Theme.weight(ctx, 1f, 0));
            ok.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                }
            });
            Button copy = Theme.button(ctx, "کپی گزارش فنی", false);
            copy.setLayoutParams(Theme.weight(ctx, 1f, 8));
            copy.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String report = SpeechGuard.latestReport(ctx);
                    copyToClipboard(ctx, message + "\n\n--- گزارش موتور بازی ---\n"
                            + (report.isEmpty() ? "(چیزی ثبت نشده است)" : report));
                    toast(ctx, "گزارش کپی شد");
                }
            });
            row.addView(ok);
            row.addView(copy);
            card.addView(row);

            d.setContentView(root);
            d.setCanceledOnTouchOutside(true);
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.setGravity(Gravity.TOP);
            }
            d.show();
            if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ card 2

    private static View buildOnlineCard(final Activity act, final SharedPreferences sp) {
        final Context ctx = act;
        LinearLayout card = Theme.card(ctx);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        addTitle(card, ctx, "🌐 اتاق آنلاین و چندنفره", "تا ۸ نفر · با دوستان روی یک شبکه یا اینترنت");

        addSection(card, ctx, "IP این گوشی");
        final Net net = detectIp();
        final TextView ipView = new TextView(ctx);
        styleIpText(ipView, net == null ? "—" : net.ip);
        final Button refresh = smallButton(ctx, "بروز");
        refresh.setContentDescription("بروزرسانی IP");
        final Button copy = smallButton(ctx, "کپی");
        card.addView(ipBox(ctx, ipView, refresh, copy));
        final TextView netInfo = addStatus(card, ctx, netLine(net));
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Net n = detectIp();
                ipView.setText(n == null ? "—" : n.ip);
                netInfo.setText(netLine(n));
            }
        });
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Net n = detectIp();
                if (n == null) {
                    toast(ctx, "ابتدا هات‌اسپات یا VPN را روشن کنید");
                    return;
                }
                copyToClipboard(ctx, n.ip);
                toast(ctx, "IP کپی شد: " + n.ip);
            }
        });

        addSection(card, ctx, "اتاق رفیق (میزبان)");
        final Button peerBtn = Theme.button(ctx, peerLabel(sp), false);
        peerBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final Button testBtn = Theme.button(ctx, "تست اتصال و پینگ", true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Theme.dp(ctx, 10f);
        testBtn.setLayoutParams(tlp);
        final TextView result = addStatus(card, ctx, "");
        result.setVisibility(View.GONE);
        card.addView(peerBtn, card.indexOfChild(result));
        card.addView(testBtn, card.indexOfChild(result));
        final Runnable openDialog = new Runnable() {
            public void run() {
                showPeerDialog(act, sp, new Runnable() {
                    public void run() {
                        peerBtn.setText(peerLabel(sp));
                        probe(act, sp.getString(KEY_PEER_IP, ""), testBtn, result);
                    }
                });
            }
        };
        peerBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openDialog.run();
            }
        });
        testBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (sp.getString(KEY_PEER_IP, "").isEmpty()) {
                    openDialog.run();
                } else {
                    probe(act, sp.getString(KEY_PEER_IP, ""), testBtn, result);
                }
            }
        });

        addDivider(card, ctx);
        TextView guide = Theme.text(ctx,
                "📶 حضوری: یکی هات‌اسپات بدهد و بقیه به آن وصل شوند.\n"
                        + "🌐 اینترنت: روی هر دو گوشی ZeroTier یا Tailscale نصب کنید و IP آن را وارد کنید.",
                12.5f, Theme.MUTED, false);
        guide.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        card.addView(guide);
        return card;
    }

    private static String peerLabel(SharedPreferences sp) {
        String ip = sp.getString(KEY_PEER_IP, "");
        if (ip == null || ip.isEmpty()) return "وارد کردن IP رفیق";
        return "IP رفیق: " + ip;
    }

    private static String netLine(Net net) {
        if (net == null) return "به وای‌فای، هات‌اسپات یا VPN وصل نیستید";
        return "شبکه: " + net.label + " · پورت‌ها: 47624 / 47625";
    }

    // ------------------------------------------------------------------ widgets

    private static void addTitle(LinearLayout card, Context ctx, String title, String sub) {
        TextView t = Theme.text(ctx, title, 17f, Theme.TEXT, true);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        card.addView(t);
        TextView s = Theme.text(ctx, sub, 12.5f, Theme.MUTED, false);
        s.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(ctx, 2f);
        s.setLayoutParams(lp);
        card.addView(s);
    }

    private static void addSection(LinearLayout card, Context ctx, String label) {
        TextView t = Theme.text(ctx, label, 12f, Theme.ACCENT, true);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(ctx, 16f);
        lp.bottomMargin = Theme.dp(ctx, 8f);
        t.setLayoutParams(lp);
        card.addView(t);
    }

    private static TextView addStatus(LinearLayout card, Context ctx, String value) {
        TextView t = Theme.text(ctx, value, 12.5f, Theme.MUTED, false);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(ctx, 8f);
        t.setLayoutParams(lp);
        card.addView(t);
        return t;
    }

    private static void addDivider(LinearLayout card, Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(ctx, 1f));
        lp.topMargin = Theme.dp(ctx, 16f);
        lp.bottomMargin = Theme.dp(ctx, 14f);
        v.setLayoutParams(lp);
        card.addView(v);
    }

    private static LinearLayout buttonRow(Context ctx) {
        LinearLayout r = Theme.row(ctx);
        r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(ctx, 10f);
        r.setLayoutParams(lp);
        return r;
    }

    private static LinearLayout toggleRow(Context ctx, Switch sw, String title, String sub) {
        LinearLayout r = Theme.row(ctx);
        r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        r.addView(sw);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = Theme.text(ctx, title, 14.5f, Theme.TEXT, true);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        col.addView(t);
        TextView s = Theme.text(ctx, sub, 12f, Theme.MUTED, false);
        s.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        col.addView(s);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.setMarginStart(Theme.dp(ctx, 12f));
        col.setLayoutParams(clp);
        r.addView(col);
        return r;
    }

    private static void styleIpText(TextView t, String ip) {
        t.setText(ip);
        t.setTextSize(19f);
        t.setTextColor(Theme.ACCENT);
        t.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        t.setTextDirection(View.TEXT_DIRECTION_LTR);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        // Shrinks automatically so even a 15-digit address never gets cut off.
        t.setAutoSizeTextTypeUniformWithConfiguration(11, 19, 1, TypedValue.COMPLEX_UNIT_SP);
        t.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private static Button smallButton(Context ctx, String label) {
        Button b = Theme.button(ctx, label, false);
        b.setTextSize(12.5f);
        int h = Theme.dp(ctx, 36f);
        b.setMinHeight(h);
        b.setMinimumHeight(h);
        b.setPadding(Theme.dp(ctx, 10f), 0, Theme.dp(ctx, 10f), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, h);
        lp.setMarginStart(Theme.dp(ctx, 6f));
        b.setLayoutParams(lp);
        return b;
    }

    private static LinearLayout ipBox(Context ctx, TextView ipView, Button refresh, Button copy) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        GradientDrawable bg = Theme.rounded(ctx, INSET, 14f);
        bg.setStroke(Theme.dp(ctx, 1f), Theme.OUTLINE);
        box.setBackground(bg);
        box.setPadding(Theme.dp(ctx, 14f), Theme.dp(ctx, 6f), Theme.dp(ctx, 6f), Theme.dp(ctx, 6f));
        box.addView(ipView);
        box.addView(refresh);
        box.addView(copy);
        return box;
    }

    /** Segmented single-choice control in the launcher's own colours. */
    private static final class Seg {
        interface Listener {
            void onPick(String value);
        }

        private final Context ctx;
        final LinearLayout view;
        private final TextView[] chips;
        private final String[] values;
        String selected;
        Listener listener;

        Seg(Context ctx, String[] labels, String[] values, String selected) {
            this.ctx = ctx;
            this.values = values;
            this.selected = selected;
            view = new LinearLayout(ctx);
            view.setOrientation(LinearLayout.HORIZONTAL);
            view.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            GradientDrawable bg = Theme.rounded(ctx, INSET, 14f);
            bg.setStroke(Theme.dp(ctx, 1f), Theme.OUTLINE);
            view.setBackground(bg);
            int p = Theme.dp(ctx, 4f);
            view.setPadding(p, p, p, p);
            view.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(ctx, 46f)));
            chips = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView chip = new TextView(ctx);
                chip.setText(labels[i]);
                chip.setGravity(Gravity.CENTER);
                chip.setTextSize(13f);
                chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                chip.setSingleLine(true);
                chip.setIncludeFontPadding(false);
                chip.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
                chip.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        select(values[idx]);
                        if (listener != null) listener.onPick(values[idx]);
                    }
                });
                chips[i] = chip;
                view.addView(chip);
            }
            refresh();
        }

        void select(String value) {
            selected = value;
            refresh();
        }

        private void refresh() {
            for (int i = 0; i < chips.length; i++) {
                boolean on = values[i].equals(selected);
                chips[i].setBackground(Theme.rounded(ctx, on ? Theme.ACCENT : Color.TRANSPARENT, 11f));
                chips[i].setTextColor(on ? Theme.ON_ACCENT : Theme.MUTED);
            }
        }
    }

    // ------------------------------------------------------------------ peer ip dialog

    private static void showPeerDialog(final Activity act, final SharedPreferences sp, final Runnable after) {
        final Context ctx = act;
        final Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout root = new FrameLayout(act);
        int side = Theme.dp(ctx, 16f);
        root.setPadding(side, Theme.dp(ctx, 28f), side, Theme.dp(ctx, 16f));

        // Scrollable so the dialog still works in landscape, where the keyboard is tall.
        ScrollView sv = new ScrollView(act);
        root.addView(sv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout card = Theme.card(ctx);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sv.addView(card);

        addTitle(card, ctx, "IP گوشی رفیق", "میزبان باید در بخش چندنفره بازی اتاق بسازد");

        final EditText field = Theme.field(ctx, sp.getString(KEY_PEER_IP, ""), "192.168.43.1");
        field.setTextDirection(View.TEXT_DIRECTION_LTR);
        field.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setSelectAllOnFocus(true);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Theme.dp(ctx, 14f);
        field.setLayoutParams(flp);
        card.addView(field);

        LinearLayout row = buttonRow(ctx);
        Button ok = Theme.button(ctx, "تست اتصال", true);
        ok.setLayoutParams(Theme.weight(ctx, 1f, 0));
        Button cancel = Theme.button(ctx, "انصراف", false);
        cancel.setLayoutParams(Theme.weight(ctx, 1f, 8));
        row.addView(ok);
        row.addView(cancel);
        card.addView(row);

        d.setContentView(root);
        d.setCanceledOnTouchOutside(true);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = field.getText() == null ? "" : field.getText().toString().trim();
                if (ip.isEmpty()) {
                    field.setError("IP را وارد کنید");
                    return;
                }
                sp.edit().putString(KEY_PEER_IP, ip).apply();
                d.dismiss();
                if (after != null) after.run();
            }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        });

        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.TOP);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.65f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    // ------------------------------------------------------------------ actions

    private static void openInstaller(Activity act, boolean pick) {
        try {
            Intent i = new Intent(act, DubbingActivity.class);
            if (pick) i.putExtra("mode", "pick");
            act.startActivity(i);
        } catch (Throwable t) {
            toast(act, "نصب‌کننده باز نشد");
        }
    }

    private static void openDownload(Context ctx) {
        try {
            copyToClipboard(ctx, "err0r.ir");
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://err0r.ir/?p=5731"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            toast(ctx, "رمز فایل (err0r.ir) کپی شد");
        } catch (Throwable t) {
            toast(ctx, "مرورگر باز نشد");
        }
    }

    private static void copyToClipboard(Context ctx, String value) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Stronghold", value));
        } catch (Throwable ignored) {
        }
    }

    private static void toast(Context ctx, String msg) {
        try {
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    private static void probe(final Activity act, final String host, final Button btn, final TextView out) {
        if (host == null || host.isEmpty()) return;
        btn.setEnabled(false);
        out.setVisibility(View.VISIBLE);
        out.setTextColor(Theme.MUTED);
        out.setText("در حال بررسی اتاق " + host + " …");
        final String[] names = {"Extreme (47625)", "Crusader (47624)"};
        new Thread(new Runnable() {
            public void run() {
                int[] ports = {47625, 47624};
                long ms = -1;
                int which = -1;
                for (int i = 0; i < ports.length; i++) {
                    long t = probePort(host, ports[i]);
                    if (t >= 0) {
                        ms = t;
                        which = i;
                        break;
                    }
                }
                final long fms = ms;
                final int fw = which;
                try {
                    act.runOnUiThread(new Runnable() {
                        public void run() {
                            btn.setEnabled(true);
                            if (fw >= 0) {
                                out.setTextColor(Theme.GOOD);
                                out.setText("✅ اتاق " + names[fw] + " باز است! پینگ: " + fms + " میلی‌ثانیه");
                            } else {
                                out.setTextColor(Theme.BAD);
                                out.setText("❌ اتاقی روی " + host + " باز نیست. میزبان باید در بخش چندنفره اتاق بسازد.");
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        }).start();
    }

    private static long probePort(String host, int port) {
        Socket s = new Socket();
        try {
            long t0 = System.nanoTime();
            s.connect(new InetSocketAddress(host, port), 1800);
            long t1 = System.nanoTime();
            return Math.max(1L, (t1 - t0) / 1000000L);
        } catch (Throwable t) {
            return -1L;
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ network

    private static final class Net {
        final String ip;
        final String label;
        final int rank;

        Net(String ip, String label, int rank) {
            this.ip = ip;
            this.label = label;
            this.rank = rank;
        }
    }

    private static Net detectIp() {
        Net best = null;
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (ni == null) continue;
                try {
                    if (!ni.isUp() || ni.isLoopback()) continue;
                } catch (Throwable ignored) {
                    continue;
                }
                String name = ni.getName() == null ? "" : ni.getName().toLowerCase(Locale.US);
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs != null && addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    String ip = a.getHostAddress();
                    if (ip == null) continue;
                    int rank = rankFor(name);
                    if (best == null || rank < best.rank) best = new Net(ip, labelFor(name, ip), rank);
                }
            }
        } catch (Throwable ignored) {
        }
        return best;
    }

    private static int rankFor(String name) {
        if (name.startsWith("zt")) return 0;
        if (name.startsWith("tun") || name.startsWith("utun") || name.startsWith("ppp") || name.contains("tailscale")) return 1;
        if (name.startsWith("wlan")) return 2;
        if (name.startsWith("ap")) return 3;
        if (name.startsWith("rndis") || name.startsWith("usb")) return 4;
        if (name.startsWith("eth")) return 5;
        if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp")) return 9;
        return 6;
    }

    private static String labelFor(String name, String ip) {
        if (name.startsWith("zt")) return "ZeroTier";
        if (name.contains("tailscale") || (ip.startsWith("100.") && (name.startsWith("tun") || name.startsWith("utun")))) return "Tailscale";
        if (name.startsWith("tun") || name.startsWith("utun") || name.startsWith("ppp")) return "VPN";
        if (name.startsWith("ap")) return "هات‌اسپات";
        if (name.startsWith("wlan")) return "وای‌فای";
        if (name.startsWith("rndis") || name.startsWith("usb")) return "USB";
        if (name.startsWith("eth")) return "اترنت";
        if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp")) return "اینترنت موبایل";
        return "شبکه محلی";
    }
}

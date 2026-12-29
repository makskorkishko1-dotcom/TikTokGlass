/*
 * SPDX-License-Identifier: GPL-3.0-only
 * TikTokGlass contributors, 2026.
 * Independently implemented decorative overlay. Exact 48.4.2 resource identifiers
 * are documented by Hushfeed contributors, GPL-3.0,
 * https://github.com/SysAdminDoc/HushFeed/blob/49ddc4d07216738af8d2cd9c5ec9ad24bba26d59/extensions/tiktok/src/main/java/app/morphe/extension/tiktok/feed/VideoOverlayHider.java
 */
package app.tiktokglass.extension;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Local, decorative glass effect behind a clear central opening. Only the known video feed
 * rail is examined; never modifies native icons, backgrounds, accessibility, hit targets,
 * listeners, animation scales, model state, or data. No capture or real background blur.
 */
public final class VisualRail {
    private static final String PACKAGE = "com.zhiliaoapp.musically";
    private static final String VERSION = "48.4.2";
    private static final long VERSION_CODE = 2024804020L;
    private static final String MAIN = "com.ss.android.ugc.aweme.main.MainActivity";
    private static final String DETAIL = "com.ss.android.ugc.aweme.detail.ui.DetailActivity";
    // Reviewed Hushfeed 48.4.2 layout names. No fallback to IDs from other versions.
    private static final String[] NAMES = {"view_rootview", "nlb", "h9n", "ik_", "h38", "kgo", "y_m"};
    private static final int MAX_NODES = 1800;
    private static final int MAX_DEPTH = 28;
    private static final int MAX_CELL_DEPTH = 14;
    private static final int MAX_RAIL_DEPTH = 7;
    private static final int MAX_CELLS = 8;
    private static final long SCAN_INTERVAL_MS = 120;
    private static final Map<View, WeakReference<Session>> SESSIONS = new WeakHashMap<>();

    private VisualRail() {}

    /** Morphe injection entrypoint; called only after the reviewed native Activity creation. */
    public static void install(Activity activity) {
        if (activity == null) return;
        final WeakReference<Activity> ref = new WeakReference<>(activity);
        try {
            new Handler(Looper.getMainLooper()).post(() -> {
                Activity current = ref.get();
                if (current == null) return;
                try {
                    installNow(current);
                } catch (RuntimeException | LinkageError ignored) {
                    // Unknown host/resource shape means the app runs normally without decoration.
                }
            });
        } catch (RuntimeException | LinkageError ignored) {
            // No effect on the host Activity.
        }
    }

    private static boolean supported(Activity activity) {
        String name = activity.getClass().getName();
        if (!MAIN.equals(name) && !DETAIL.equals(name)) return false;
        if (activity.isFinishing() || activity.isDestroyed() || !PACKAGE.equals(activity.getPackageName())) return false;
        try {
            PackageInfo info = activity.getPackageManager().getPackageInfo(PACKAGE, 0);
            long code = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            return VERSION.equals(info.versionName) && code == VERSION_CODE;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static int[] ids(Resources resources) {
        int[] result = new int[NAMES.length];
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < result.length; i++) {
            int id = resources.getIdentifier(NAMES[i], "id", PACKAGE);
            if (id == 0 || !seen.add(id)) return null;
            result[i] = id;
        }
        return result;
    }

    private static void installNow(Activity activity) {
        if (!supported(activity)) return;
        View root = activity.findViewById(android.R.id.content);
        if (!(root instanceof ViewGroup)) return;
        int[] ids = ids(activity.getResources());
        if (ids == null) return;
        GlassSettings.initialize(activity);
        if (!GlassSettings.glassEnabled()) return;
        WeakReference<Session> ref = SESSIONS.get(root);
        Session session = ref == null ? null : ref.get();
        if (session == null) {
            session = new Session(activity, root, ids);
            SESSIONS.put(root, new WeakReference<>(session));
            root.addOnAttachStateChangeListener(session);
        }
        session.watch();
    }

    private static final class Budget {
        int visited;
        boolean exhausted;
        boolean enter(int depth, int limit) {
            if (++visited > MAX_NODES || depth > limit) {
                exhausted = true;
                return false;
            }
            return true;
        }
    }

    private static boolean visible(View view) {
        return view.getVisibility() == View.VISIBLE && view.isShown();
    }

    private static boolean isCell(View view, int[] ids) {
        if (!(view instanceof ViewGroup) || view.getId() != ids[0]) return false;
        // Do not rely on an obfuscated ID alone: the reviewed feed root has this class name.
        Class<?> type = view.getClass();
        for (int i = 0; i < 12 && type != null; i++, type = type.getSuperclass()) {
            if ("VideoViewCellRootView".equals(type.getSimpleName())) return true;
        }
        return false;
    }

    private static void findCells(View view, int depth, Budget budget, int[] ids, List<View> cells) {
        if (!budget.enter(depth, MAX_DEPTH) || !visible(view)) return;
        if (isCell(view, ids)) {
            if (cells.size() >= MAX_CELLS) {
                budget.exhausted = true;
                return;
            }
            cells.add(view);
            return; // Never search another cell or a non-feed surface through this cell.
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount() && !budget.exhausted; i++) {
                findCells(group.getChildAt(i), depth + 1, budget, ids, cells);
            }
        }
    }

    private static void findRails(View view, int depth, Budget budget, int[] ids, List<View> rails) {
        if (!budget.enter(depth, MAX_CELL_DEPTH) || !visible(view)) return;
        if (depth != 0 && isCell(view, ids)) return;
        if (view.getId() == ids[1]) {
            if (view instanceof ViewGroup) rails.add(view);
            else budget.exhausted = true;
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount() && !budget.exhausted; i++) {
                findRails(group.getChildAt(i), depth + 1, budget, ids, rails);
            }
        }
    }

    private static View slotOf(View button, View rail, int slotId) {
        ViewParent p = button.getParent();
        View slot = null;
        // Some stock wrappers have one extra row. Preserve all original hierarchy and bounds.
        for (int i = 0; p instanceof View && i < MAX_RAIL_DEPTH; i++) {
            View view = (View) p;
            if (view == rail) return slot;
            if (view.getId() == slotId) {
                if (!(view instanceof ViewGroup) || i >= 3 || slot != null) return null;
                slot = view;
            }
            p = view.getParent();
        }
        return null;
    }

    private static void findButtons(View view, int depth, Budget budget, int[] ids,
                                    View[] buttons, boolean[] ambiguous) {
        if (!budget.enter(depth, MAX_RAIL_DEPTH)) return;
        for (int i = 0; i < buttons.length; i++) {
            if (view.getId() == ids[i + 3]) {
                if (buttons[i] != null) ambiguous[0] = true;
                buttons[i] = view;
                return; // Never enter a control's own view tree.
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount() && !budget.exhausted; i++) {
                findButtons(group.getChildAt(i), depth + 1, budget, ids, buttons, ambiguous);
            }
        }
    }

    private static void collectRail(View rail, Budget budget, int[] ids, Map<View, Integer> wanted) {
        View[] buttons = new View[4];
        boolean[] ambiguous = {false};
        findButtons(rail, 0, budget, ids, buttons, ambiguous);
        if (ambiguous[0] || budget.exhausted) return;
        Set<View> slots = Collections.newSetFromMap(new IdentityHashMap<>());
        // Strict stock shape; unknown/incomplete rail receives nothing. A known control may be
        // hidden legitimately; preserve its visibility, and draw only visible native buttons.
        for (View button : buttons) {
            if (button == null) return;
            View slot = slotOf(button, rail, ids[2]);
            if (slot == null || !slots.add(slot)) return;
        }
        for (int i = 0; i < buttons.length; i++) {
            View button = buttons[i];
            if (visible(button) && button.getWidth() > 0 && button.getHeight() > 0) {
                wanted.put(button, i); // role 0 like; 1 comment; 2 save; 3 share
            }
        }
    }

    private static final class Session implements ViewTreeObserver.OnGlobalLayoutListener,
            View.OnAttachStateChangeListener {
        final WeakReference<Activity> activity;
        final WeakReference<View> root;
        final int[] ids;
        final Map<View, Halo> overlays = new WeakHashMap<>();
        ViewTreeObserver observer;
        private final Handler main = new Handler(Looper.getMainLooper());
        private long lastScan = -1;
        private boolean pending;
        private final Runnable queued = () -> {
            pending = false;
            refresh();
        };
        private final View.OnAttachStateChangeListener targetLifecycle =
                new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View view) {}
                    @Override public void onViewDetachedFromWindow(View view) {
                        remove(view);
                    }
                };

        Session(Activity activity, View root, int[] ids) {
            this.activity = new WeakReference<>(activity);
            this.root = new WeakReference<>(root);
            this.ids = ids;
        }

        void watch() {
            View view = root.get();
            if (view == null || !view.isAttachedToWindow()) return;
            ViewTreeObserver next = view.getViewTreeObserver();
            if (next != observer) {
                unwatch();
                observer = next;
                if (observer.isAlive()) observer.addOnGlobalLayoutListener(this);
            }
            onGlobalLayout();
        }

        private void cancelPending() {
            if (pending) main.removeCallbacks(queued);
            pending = false;
        }

        void unwatch() {
            cancelPending();
            lastScan = -1;
            if (observer != null && observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
            observer = null;
        }

        private void remove(View view) {
            Halo old = overlays.remove(view);
            if (old != null) {
                try { view.getOverlay().remove(old); }
                catch (RuntimeException ignored) {}
                view.removeOnAttachStateChangeListener(targetLifecycle);
            }
        }

        void clear() {
            for (View view : new ArrayList<>(overlays.keySet())) {
                if (view != null) remove(view);
            }
            overlays.clear();
        }

        @Override public void onViewAttachedToWindow(View view) { watch(); }
        @Override public void onViewDetachedFromWindow(View view) {
            unwatch();
            clear();
        }

        private boolean active() {
            Activity owner = activity.get();
            View view = root.get();
            if (owner == null || view == null || owner.isFinishing() || owner.isDestroyed()
                    || !view.isAttachedToWindow()) {
                clear();
                unwatch();
                return false;
            }
            if (!GlassSettings.glassEnabled()) {
                clear();
                cancelPending();
                lastScan = -1;
                return false;
            }
            return true;
        }

        /** Cheap ancestry-only check between bounded full scans; removes moved/recycled views. */
        private boolean stillNative(View target) {
            if (target == null || !target.isAttachedToWindow() || !visible(target)) return false;
            Halo existing = overlays.get(target);
            if (existing == null || target.getId() != ids[existing.role + 3]) return false;
            View rail = null, cell = null;
            ViewParent parent = target.getParent();
            for (int i = 0; parent instanceof View && i < MAX_RAIL_DEPTH + MAX_CELL_DEPTH + MAX_DEPTH; i++) {
                View v = (View) parent;
                if (rail == null && v.getId() == ids[1]) rail = v;
                else if (rail != null && cell == null && isCell(v, ids)) cell = v;
                if (v == root.get()) return rail != null && cell != null
                        && slotOf(target, rail, ids[2]) != null;
                parent = v.getParent();
            }
            return false;
        }

        @Override public void onGlobalLayout() {
            try {
                if (!active()) return;
                for (View target : new ArrayList<>(overlays.keySet())) {
                    if (target != null && !stillNative(target)) remove(target);
                }
                long now = SystemClock.uptimeMillis();
                if (lastScan < 0 || now - lastScan >= SCAN_INTERVAL_MS) {
                    cancelPending();
                    refresh();
                } else if (!pending) {
                    // One pending callback only, scheduled by an actual layout event.
                    pending = true;
                    if (!main.postDelayed(queued, SCAN_INTERVAL_MS - (now - lastScan))) pending = false;
                }
            } catch (RuntimeException | LinkageError ignored) {
                clear();
                unwatch();
            }
        }

        private void refresh() {
            try {
                if (!active()) return;
                View view = root.get();
                if (view == null) return;
                lastScan = SystemClock.uptimeMillis();
                Budget budget = new Budget();
                List<View> cells = new ArrayList<>();
                findCells(view, 0, budget, ids, cells);
                Map<View, Integer> wanted = new IdentityHashMap<>();
                for (View cell : cells) {
                    if (budget.exhausted) break;
                    List<View> rails = new ArrayList<>();
                    findRails(cell, 0, budget, ids, rails);
                    if (rails.size() == 1) collectRail(rails.get(0), budget, ids, wanted);
                }
                if (budget.exhausted) wanted.clear();
                Iterator<Map.Entry<View, Halo>> it = overlays.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<View, Halo> entry = it.next();
                    View target = entry.getKey();
                    if (!wanted.containsKey(target)) {
                        if (target != null) {
                            target.getOverlay().remove(entry.getValue());
                            target.removeOnAttachStateChangeListener(targetLifecycle);
                        }
                        it.remove();
                    }
                }
                int opacity = clamp(GlassSettings.opacityPercent(), 20, 100);
                int likeSize = clamp(GlassSettings.likeSizePercent(), 75, 125);
                int otherSize = clamp(GlassSettings.otherSizePercent(), 75, 125);
                for (Map.Entry<View, Integer> entry : wanted.entrySet()) {
                    View target = entry.getKey();
                    Halo halo = overlays.get(target);
                    int size = entry.getValue() == 0 ? likeSize : otherSize;
                    if (halo == null) {
                        halo = new Halo(entry.getValue());
                        halo.adjust(opacity, size);
                        halo.setBounds(0, 0, target.getWidth(), target.getHeight());
                        target.getOverlay().add(halo);
                        overlays.put(target, halo);
                        target.addOnAttachStateChangeListener(targetLifecycle);
                    } else {
                        halo.adjust(opacity, size);
                        Rect b = halo.getBounds();
                        if (b.width() != target.getWidth() || b.height() != target.getHeight()) {
                            halo.setBounds(0, 0, target.getWidth(), target.getHeight());
                        }
                    }
                }
            } catch (RuntimeException | LinkageError ignored) {
                clear();
                unwatch();
            }
        }
    }

    static int clamp(int n, int min, int max) { return Math.max(min, Math.min(max, n)); }

    /** Decorative overlay uses an optically gray rim and transparent center, never a view or dialog. */
    static final class Halo extends Drawable {
        final int role;
        Halo(int role) { this.role = role; }
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF plate = new RectF();
        private int opacity = 72, size = 100, alpha = 255;
        private RadialGradient satin;
        private LinearGradient rim;
        private float stroke, radius;
        private ColorFilter colorFilter;

        void adjust(int opacity, int size) {
            if (this.opacity != opacity || this.size != size) {
                this.opacity = opacity;
                this.size = size;
                prepare(getBounds());
                invalidateSelf();
            }
        }

        @Override protected void onBoundsChange(Rect bounds) { prepare(bounds); }

        private void prepare(Rect bounds) {
            float min = Math.min(bounds.width(), bounds.height());
            // 125% remains within native bounds. The native icon and hit target stay untouched.
            radius = min * .376f * (size / 100f);
            float cx = bounds.exactCenterX(), cy = bounds.exactCenterY();
            plate.set(cx - radius, cy - radius, cx + radius, cy + radius);
            stroke = Math.max(.65f, radius * .055f);
            if (radius <= 0) {
                satin = null;
                rim = null;
                return;
            }
            // Centre stays fully transparent. The restrained graphite/silver band never masks
            // the actual native icon, selection state or count, and needs no capture.
            satin = new RadialGradient(cx, cy, radius,
                    new int[]{0x00000000, 0x00000000, grey(47, 30), grey(72, 96), grey(190, 40)},
                    new float[]{0f, .67f, .84f, .97f, 1f}, Shader.TileMode.CLAMP);
            rim = new LinearGradient(cx, cy-radius, cx, cy+radius,
                    new int[]{grey(235, 145), grey(160, 64), grey(70, 140)},
                    new float[]{0f, .54f, 1f}, Shader.TileMode.CLAMP);
        }

        private int grey(int value, int baselineAlpha) {
            int a = Math.round(baselineAlpha * opacity / 100f);
            return (a << 24) | value << 16 | value << 8 | value;
        }

        @Override public void draw(Canvas canvas) {
            if (satin == null || rim == null || alpha == 0) return;
            paint.setAlpha(alpha);
            paint.setColorFilter(colorFilter);
            paint.setShader(satin);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawOval(plate, paint);
            paint.setShader(rim);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            canvas.drawOval(plate, paint);
            paint.setShader(null);
        }

        @Override public void setAlpha(int alpha) {
            this.alpha = clamp(alpha, 0, 255);
            invalidateSelf();
        }
        @Override public void setColorFilter(ColorFilter colorFilter) {
            this.colorFilter = colorFilter;
            invalidateSelf();
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}

package dev.jason.gboardpatches.extension.typingsuggestions;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.customstickers.GboardCustomStickersSuggestions;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

/** The chip row drawn over the top of the keyboard, placed like the calculator's chips. */
final class GboardTypingSuggestionsView {
    static final String TAG = "gboard-patches-typing-suggestions";
    private static final int HEIGHT_DP = 44;
    private static final int DEFAULT_HEADER_DP = 48;

    private GboardTypingSuggestionsView() { }

    interface Actions {
        void shortcut(String shortcut);

        void sticker(GboardCustomStickersSuggestions.Match match);

        void dismiss();
    }

    static int thumbnailSize(Context context) {
        return dp(context, HEIGHT_DP - 8);
    }

    static void show(FrameLayout host, List<String> shortcuts,
            List<GboardTypingSuggestionsRuntime.StickerChip> stickers, Actions actions) {
        int[] hostLocation = new int[2];
        host.getLocationOnScreen(hostLocation);
        int keyboardTop = findKeyboardPanelTop(host, host, hostLocation[1], Integer.MAX_VALUE, 0);
        if (keyboardTop == Integer.MAX_VALUE) {
            removeFrom(host);
            return;
        }
        Context context = host.getContext();
        removeFrom(host);
        int top = Math.max(0, keyboardTop - hostLocation[1]);
        int height = headerHeight(host, host, keyboardTop, 0, 0);
        if (height == 0) height = dp(context, DEFAULT_HEADER_DP);
        // The row covers Gboard's word suggestions completely, in the strip's own color.
        int strip = stripColor(host, top);
        boolean darkStrip = luminance(strip) < 0.5;
        int surface = blend(strip, darkStrip ? Color.WHITE : Color.BLACK, 0.08f);
        int textColor = darkStrip ? Color.WHITE : 0xff202124;

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 4), 0, dp(context, 4), 0);
        for (String shortcut : shortcuts) {
            TextView chip = new TextView(context);
            chip.setText(shortcut);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setMaxWidth(dp(context, 160));
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            chip.setTextColor(textColor);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(context, 14), 0, dp(context, 14), 0);
            chip.setContentDescription(shortcut);
            chip.setOnClickListener(clicked -> actions.shortcut(shortcut));
            row.addView(styled(chip, surface), chipParams(context,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        int size = thumbnailSize(context);
        for (GboardTypingSuggestionsRuntime.StickerChip sticker : stickers) {
            ImageView chip = new ImageView(context);
            chip.setImageBitmap(sticker.thumbnail);
            chip.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int inset = dp(context, 2);
            chip.setPadding(inset, inset, inset, inset);
            chip.setContentDescription(sticker.match.fileName);
            chip.setOnClickListener(clicked -> actions.sticker(sticker.match));
            row.addView(styled(chip, surface), chipParams(context, size));
        }

        TextView close = new TextView(context);
        close.setText("×");
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        close.setTextColor(textColor);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription(GboardSettingsText.get(context,
                R.string.gboard_patches_typing_suggestions_hide));
        close.setOnClickListener(clicked -> actions.dismiss());
        row.addView(styled(close, surface), chipParams(context, dp(context, 40)));

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setTag(TAG);
        scroll.setBackgroundColor(strip);
        scroll.setClickable(true);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setElevation(dp(context, 24));
        int chipHeight = Math.min(height, dp(context, HEIGHT_DP)) - dp(context, 6);
        FrameLayout.LayoutParams rowParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, chipHeight);
        rowParams.gravity = Gravity.CENTER_VERTICAL;
        scroll.addView(row, rowParams);

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        params.gravity = Gravity.TOP;
        params.topMargin = top;
        host.addView(scroll, params);
        scroll.bringToFront();
    }

    /** Height of the suggestion strip: the full-width bar that starts at the keyboard top. */
    private static int headerHeight(FrameLayout host, View current, int keyboardTop, int best,
            int depth) {
        if (current == null || depth > 16 || current.getVisibility() != View.VISIBLE
                || TAG.equals(current.getTag())) {
            return best;
        }
        if (current != host && current.getWidth() >= Math.round(host.getWidth() * 0.85f)) {
            int[] location = new int[2];
            current.getLocationOnScreen(location);
            int height = current.getHeight();
            if (Math.abs(location[1] - keyboardTop) <= 2
                    && height >= dp(host.getContext(), 32) && height <= dp(host.getContext(), 80)) {
                best = Math.max(best, height);
            }
        }
        if (current instanceof ViewGroup group) {
            for (int index = 0; index < group.getChildCount(); index++) {
                best = headerHeight(host, group.getChildAt(index), keyboardTop, best, depth + 1);
            }
        }
        return best;
    }

    /** Samples the strip's background near its right edge, where no suggestion text sits. */
    private static int stripColor(FrameLayout host, int top) {
        boolean dark = (host.getContext().getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int fallback = dark ? 0xff202124 : 0xffffffff;
        try {
            Bitmap pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(pixel);
            canvas.translate(-(host.getWidth() - dp(host.getContext(), 2)),
                    -(top + dp(host.getContext(), 3)));
            host.draw(canvas);
            int color = pixel.getPixel(0, 0);
            pixel.recycle();
            return Color.alpha(color) == 255 ? color : fallback;
        } catch (Throwable unavailable) {
            return fallback;
        }
    }

    private static double luminance(int color) {
        return (0.299 * Color.red(color) + 0.587 * Color.green(color)
                + 0.114 * Color.blue(color)) / 255.0;
    }

    private static int blend(int from, int to, float amount) {
        return Color.rgb(
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * amount),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * amount),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * amount));
    }

    static void removeFrom(FrameLayout host) {
        if (host == null) return;
        for (int index = host.getChildCount() - 1; index >= 0; index--) {
            if (TAG.equals(host.getChildAt(index).getTag())) host.removeViewAt(index);
        }
    }

    private static View styled(View chip, int surface) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(surface);
        background.setCornerRadius(dp(chip.getContext(), 20));
        chip.setBackground(background);
        chip.setClickable(true);
        chip.setFocusable(true);
        return chip;
    }

    private static LinearLayout.LayoutParams chipParams(Context context, int width) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                width, ViewGroup.LayoutParams.MATCH_PARENT);
        int margin = dp(context, 4);
        params.setMargins(margin, 0, margin, 0);
        return params;
    }

    // Same search as GboardCalculatorSuggestionView: the topmost wide, tall child that reaches
    // the bottom of the input view is the key area.
    private static int findKeyboardPanelTop(FrameLayout host, View current,
            int hostScreenTop, int bestScreenTop, int depth) {
        if (current == null || depth > 16 || current.getVisibility() != View.VISIBLE
                || !current.isAttachedToWindow()) {
            return bestScreenTop;
        }
        if (current != host && !TAG.equals(current.getTag())
                && current.getWidth() >= Math.round(host.getWidth() * 0.85f)
                && current.getHeight() >= dp(host.getContext(), 160)) {
            int[] location = new int[2];
            current.getLocationOnScreen(location);
            int hostBottom = hostScreenTop + host.getHeight();
            int minimumTop = hostScreenTop + host.getHeight() / 3;
            if (location[1] >= minimumTop
                    && location[1] + current.getHeight()
                    >= hostBottom - dp(host.getContext(), 48)) {
                bestScreenTop = Math.min(bestScreenTop, location[1]);
            }
        }
        if (current instanceof ViewGroup group) {
            for (int index = 0; index < group.getChildCount(); index++) {
                bestScreenTop = findKeyboardPanelTop(host, group.getChildAt(index),
                        hostScreenTop, bestScreenTop, depth + 1);
            }
        }
        return bestScreenTop;
    }

    private static int dp(Context context, int value) {
        return Math.max(1, Math.round(value * context.getResources().getDisplayMetrics().density));
    }
}

package dev.jason.gboardpatches.extension.typingsuggestions;

import android.content.Context;
import android.content.res.Configuration;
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

import dev.jason.gboardpatches.extension.customstickers.GboardCustomStickersSuggestions;

/** The chip row drawn over the top of the keyboard, placed like the calculator's chips. */
final class GboardTypingSuggestionsView {
    static final String TAG = "gboard-patches-typing-suggestions";
    private static final int HEIGHT_DP = 44;

    private GboardTypingSuggestionsView() { }

    interface Actions {
        void shortcut(String shortcut);

        void sticker(GboardCustomStickersSuggestions.Match match);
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
        boolean dark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int surface = dark ? 0xff303134 : 0xfff1f3f4;
        int textColor = dark ? Color.WHITE : 0xff202124;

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

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setTag(TAG);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setElevation(dp(context, 24));
        scroll.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        removeFrom(host);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, HEIGHT_DP));
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.topMargin = Math.max(0, keyboardTop - hostLocation[1] + dp(context, 4));
        host.addView(scroll, params);
        scroll.bringToFront();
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
        params.setMargins(margin, dp(context, 2), margin, dp(context, 2));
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

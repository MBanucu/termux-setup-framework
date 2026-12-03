/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/**
 * The vertical page column that keeps the readable measure on a wide window.
 *
 * <p>On a phone the column takes the available width, exactly like a
 * match-parent {@link LinearLayout}, so portrait layouts keep their existing
 * insets and card widths. On a tablet or in landscape it stops at
 * {@link SetupLayout#CONTENT_MAX_WIDTH_DP}; the page that owns it centres it and
 * leaves the extra width as margin instead of stretching cards and text lines.
 *
 * <p>The cap is applied while measuring, so a window resize or a density change
 * does not need a new view tree. On a scrollable stage the column sits inside
 * the page's single scroll container; it never adds one of its own.
 */
final class ContentColumn extends LinearLayout {

    ContentColumn(Context context) {
        super(context);
        setOrientation(VERTICAL);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        int available = View.MeasureSpec.getMode(widthMeasureSpec) == View.MeasureSpec.UNSPECIFIED
                ? SetupLayout.px(SetupLayout.CONTENT_MAX_WIDTH_DP, density)
                : View.MeasureSpec.getSize(widthMeasureSpec);
        int width = SetupLayout.contentColumnWidthPx(available, density);
        super.onMeasure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                heightMeasureSpec);
    }
}

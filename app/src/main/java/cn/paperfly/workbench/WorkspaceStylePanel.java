package cn.paperfly.workbench;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import cn.paperfly.workbench.model.ImeWidthCompatChoice;
import cn.paperfly.workbench.model.WorkspaceStyle;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Streamlined background & fine-tuning panel; quick rail position, card size, and aspect ratio live on StageMenu. */
final class WorkspaceStylePanel {
    static final class ImeCompatUi {
        final String imePackage;
        final String imeLabel;
        final ImeWidthCompatChoice currentChoice;
        final ImeCanvasCompat.Resolution autoResolution;
        final BiConsumer<ImeWidthCompatChoice, Runnable> applyChoice;

        ImeCompatUi(String imePackage, String imeLabel, ImeWidthCompatChoice currentChoice,
                    ImeCanvasCompat.Resolution autoResolution,
                    BiConsumer<ImeWidthCompatChoice, Runnable> applyChoice) {
            this.imePackage = imePackage == null ? "" : imePackage;
            this.imeLabel = (imeLabel == null || imeLabel.trim().isEmpty()) ? this.imePackage : imeLabel.trim();
            this.currentChoice = currentChoice == null ? ImeWidthCompatChoice.AUTO : currentChoice;
            this.autoResolution = autoResolution == null ? ImeCanvasCompat.Resolution.INACTIVE : autoResolution;
            this.applyChoice = applyChoice;
        }
    }

    private static final int[][] PALETTES = {
            {0xff141d2b, 0xff274049, 0xff162131},
            {0xff202124, 0xff202124, 0xff202124},
            {0xff122b25, 0xff345b45, 0xff152a22},
            {0xff665e55, 0xff665e55, 0xff665e55},
            {0xff201b38, 0xff514466, 0xff211d34}
    };

    static void show(Activity activity, WorkspaceStyle value, Consumer<Dialog> show, Consumer<WorkspaceStyle> apply, Runnable image) {
        show(activity, value, false, null, show, (style, parallel) -> apply.accept(style), image);
    }

    static void show(Activity activity, WorkspaceStyle value, boolean parallel, Consumer<Dialog> show, BiConsumer<WorkspaceStyle, Boolean> apply, Runnable image) {
        show(activity, value, parallel, null, show, apply, image);
    }

    static void show(Activity activity, WorkspaceStyle value, boolean parallel, ImeCompatUi imeCompat,
                     Consumer<Dialog> show, BiConsumer<WorkspaceStyle, Boolean> apply, Runnable image) {
        boolean stageMode = !parallel;
        WorkbenchDialog dialog = new WorkbenchDialog(activity,
                stageMode ? "背景与微调" : "背景与输入法",
                stageMode ? "背景壁纸、侧栏宽度、主窗缩放与输入法宽度兼容" : "选择工作台背景颜色、壁纸与输入法宽度兼容",
                460);
        Context c = dialog.getContext();
        LinearLayout box = dialog.body;

        BackgroundChoices backgrounds = new BackgroundChoices(c, value);
        WorkbenchUi.section(box, "背景");
        box.addView(backgrounds);
        WorkbenchUi.space(box, 8);
        dialog.row(WorkbenchIcon.Kind.IMAGE, "选择背景图片",
                value.wallpaperBackground ? "当前：桌面壁纸 · 虚化"
                        : value.backgroundUri.isEmpty() ? "当前：颜色背景" : "当前：自选图片",
                true, false, image);

        final SeekBar widthSlider;
        final int initialWidthProgress;
        final SeekBar scaleSlider;
        if (stageMode) {
            WorkbenchUi.section(box, "台前调度微调");
            widthSlider = WorkbenchUi.slider(c, box, "侧栏宽度", value.landscapeRailDp, 70, 260, " dp");
            initialWidthProgress = widthSlider.getProgress();
            WorkbenchUi.space(box, 10);
            scaleSlider = WorkbenchUi.slider(c, box, "主窗显示缩放", Math.round(value.primaryScale * 100), 60, 100, "%");
        } else {
            widthSlider = null;
            initialWidthProgress = 0;
            scaleSlider = null;
        }

        final WorkbenchUi.Choices imeChoices;
        if (imeCompat != null && !imeCompat.imePackage.isEmpty()) {
            WorkbenchUi.section(box, "输入法兼容");
            LinearLayout imeHeader = new LinearLayout(c);
            imeHeader.setGravity(Gravity.CENTER_VERTICAL);
            imeHeader.setPadding(WorkbenchUi.dp(c, 4), 0, WorkbenchUi.dp(c, 4), WorkbenchUi.dp(c, 8));
            TextView imeTitle = WorkbenchUi.text(c, "当前输入法宽度兼容", 14, WorkbenchUi.INK);
            imeHeader.addView(imeTitle, new LinearLayout.LayoutParams(0, -2, 1));
            TextView imeName = WorkbenchUi.text(c, imeCompat.imeLabel, 12, WorkbenchUi.MUTED);
            imeName.setMaxLines(1);
            imeName.setEllipsize(TextUtils.TruncateAt.END);
            imeName.setPadding(WorkbenchUi.dp(c, 8), 0, 0, 0);
            imeHeader.addView(imeName, new LinearLayout.LayoutParams(-2, -2));
            box.addView(imeHeader);
            TextView imeHint = WorkbenchUi.text(c, ImeCanvasCompat.hintFor(imeCompat.currentChoice, imeCompat.autoResolution), 12, WorkbenchUi.MUTED);
            imeHint.setPadding(WorkbenchUi.dp(c, 4), WorkbenchUi.dp(c, 8), WorkbenchUi.dp(c, 4), 0);
            imeHint.setMaxLines(2);
            imeChoices = new WorkbenchUi.Choices(c, new String[]{"默认", "宽度对齐", "始终 1:1"},
                    imeChoiceIndex(imeCompat.currentChoice),
                    index -> imeHint.setText(ImeCanvasCompat.hintFor(imeChoiceAt(index), imeCompat.autoResolution)));
            imeChoices.setContentDescription("当前输入法宽度兼容");
            box.addView(imeChoices);
            box.addView(imeHint);
        } else {
            imeChoices = null;
        }

        dialog.action("取消", false, dialog::dismiss);
        dialog.action("应用", true, () -> {
            int selected = backgrounds.selected;
            int rail = widthSlider == null || widthSlider.getProgress() == initialWidthProgress
                    ? value.landscapeRailDp : widthSlider.getProgress() + 70;
            float primaryScale = scaleSlider == null ? value.primaryScale : (scaleSlider.getProgress() + 60) / 100f;
            int[] colors = selected < 2
                    ? new int[]{value.backgroundStart, value.backgroundMiddle, value.backgroundEnd}
                    : PALETTES[selected - 2];
            ImeWidthCompatChoice nextImeChoice = imeChoices == null ? null : imeChoiceAt(imeChoices.selected());
            boolean imeChoiceChanged = imeCompat != null && nextImeChoice != null && nextImeChoice != imeCompat.currentChoice;
            boolean styleUnchanged = selected == 0 && rail == value.landscapeRailDp
                    && Math.abs(primaryScale - value.primaryScale) < .001f;
            if (styleUnchanged) {
                dialog.runAfterDismiss(() -> {
                    if (imeChoiceChanged && imeCompat.applyChoice != null) imeCompat.applyChoice.accept(nextImeChoice, null);
                    else apply.accept(value, parallel);
                });
                return;
            }
            WorkspaceStyle changed = new WorkspaceStyle(
                    colors[0], colors[1], colors[2],
                    rail == value.landscapeRailDp ? value.portraitRailDp : Math.max(70, Math.round(rail * .59f)),
                    rail,
                    rail == value.landscapeRailDp ? value.maxRailFraction : Math.max(.35f, value.maxRailFraction),
                    value.railRight, value.cardMode, primaryScale,
                    selected == 0 ? value.backgroundUri : "",
                    value.aspectRatio,
                    selected == 1 || (selected == 0 && value.wallpaperBackground),
                    value.phonePortraitEdge, value.railHidden, value.railEdge);
            dialog.runAfterDismiss(() -> {
                if (imeChoiceChanged && imeCompat.applyChoice != null) {
                    imeCompat.applyChoice.accept(nextImeChoice, () -> apply.accept(changed, parallel));
                } else {
                    apply.accept(changed, parallel);
                }
            });
        });
        show.accept(dialog);
    }

    private static int imeChoiceIndex(ImeWidthCompatChoice choice) {
        if (choice == ImeWidthCompatChoice.ALIGN_WIDTH) return 1;
        if (choice == ImeWidthCompatChoice.NATIVE_1_1) return 2;
        return 0;
    }

    private static ImeWidthCompatChoice imeChoiceAt(int index) {
        if (index == 1) return ImeWidthCompatChoice.ALIGN_WIDTH;
        if (index == 2) return ImeWidthCompatChoice.NATIVE_1_1;
        return ImeWidthCompatChoice.AUTO;
    }

    private static final class BackgroundChoices extends LinearLayout {
        int selected;
        final View[] options = new View[7];

        BackgroundChoices(Context c, WorkspaceStyle style) {
            super(c);
            setOrientation(VERTICAL);
            String[] names = {"保留当前", "桌面壁纸", "深海", "石墨", "森林", "暖灰", "紫夜"};
            for (int start = 0; start < 7; start += 3) {
                LinearLayout row = new LinearLayout(c);
                LayoutParams rl = new LayoutParams(-1, -2);
                rl.bottomMargin = WorkbenchUi.dp(c, 8);
                addView(row, rl);
                for (int col = 0; col < 3; col++) {
                    int index = start + col;
                    LayoutParams lp = new LayoutParams(0, WorkbenchUi.dp(c, 60), 1);
                    if (col > 0) lp.leftMargin = WorkbenchUi.dp(c, 8);
                    if (index >= 7) {
                        row.addView(new View(c), lp);
                        continue;
                    }
                    LinearLayout tile = WorkbenchUi.column(c);
                    tile.setGravity(Gravity.CENTER);
                    tile.setContentDescription(names[index] + "背景");
                    tile.setFocusable(true);
                    int[] colors = index == 0
                            ? new int[]{style.backgroundStart, style.backgroundMiddle, style.backgroundEnd}
                            : index == 1 ? new int[]{0xff5bbba8, 0xff567cba, 0xff9c71b6} : PALETTES[index - 2];
                    View swatch = new View(c);
                    GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
                    gradient.setCornerRadius(WorkbenchUi.dp(c, 5));
                    swatch.setBackground(gradient);
                    tile.addView(swatch, new LayoutParams(WorkbenchUi.dp(c, 38), WorkbenchUi.dp(c, 18)));
                    TextView label = WorkbenchUi.text(c, names[index], 12, WorkbenchUi.INK);
                    label.setGravity(Gravity.CENTER);
                    label.setPadding(0, WorkbenchUi.dp(c, 6), 0, 0);
                    tile.addView(label);
                    row.addView(tile, lp);
                    options[index] = tile;
                    tile.setOnClickListener(v -> select(index));
                }
            }
            select(0);
        }

        void select(int value) {
            selected = value;
            for (int i = 0; i < options.length; i++) {
                GradientDrawable bg = WorkbenchUi.shape(getContext(), i == selected ? 0x26ffffff : WorkbenchUi.TILE, 14);
                bg.setStroke(WorkbenchUi.dp(getContext(), i == selected ? 1.5f : .75f),
                        i == selected ? WorkbenchUi.ACCENT : WorkbenchUi.LINE);
                options[i].setBackground(bg);
                options[i].setSelected(i == selected);
            }
        }
    }
}

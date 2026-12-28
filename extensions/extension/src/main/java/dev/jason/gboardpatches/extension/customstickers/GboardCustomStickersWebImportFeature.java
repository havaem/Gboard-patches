package dev.jason.gboardpatches.extension.customstickers;

import static dev.jason.gboardpatches.extension.customstickers.GboardCustomStickersUi.runSafely;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;

/** Shows the images of a linked web page; the picked ones become a new sticker pack. */
final class GboardCustomStickersWebImportFeature implements GboardPatchesSettingsContract.Feature {
    private static final String TAG = "GboardPatches";
    private final GboardCustomStickersUi ui;
    private final Set<File> selected = new LinkedHashSet<>();
    private volatile List<File> images = Collections.emptyList();
    private volatile String title = "";
    // Progress text while loading or saving; null when idle.
    private volatile String busy;
    private volatile boolean saving;

    GboardCustomStickersWebImportFeature(GboardCustomStickersUi ui) {
        this.ui = ui;
    }

    @Override
    public String getEntryTitle() {
        return ui.entryTitle;
    }

    @Override
    public String getEntrySummary() {
        return "";
    }

    /** Saving ends by closing this page, so it must still be the open one. */
    @Override
    public boolean onBackRequested(GboardPatchesSettingsContract.FeatureHost host) {
        return saving;
    }

    /** Call on the main thread. */
    void load(GboardPatchesSettingsContract.FeatureHost host, Context context, String link) {
        busy = ui.text(R.string.gboard_patches_custom_stickers_web_opening, "Opening the page…");
        try {
            GboardCustomStickersWebPage.open(context, link, page -> {
                title = page.title;
                background(() -> download(host, context, page.images));
            });
        } catch (RuntimeException noBrowser) {
            // Android System WebView can be disabled or missing.
            Log.w(TAG, "Failed to open the web page", noBrowser);
            busy = null;
        }
        GboardPatchesSettingsContract.refresh(host);
    }

    private void download(GboardPatchesSettingsContract.FeatureHost host, Context context,
            List<String> links) {
        int[] done = new int[1];
        try {
            images = GboardCustomStickersWebPage.download(context, links, () -> {
                busy = String.format(Locale.ROOT, ui.text(
                        R.string.gboard_patches_custom_stickers_web_downloading,
                        "Downloading images: %1$d of %2$d"), ++done[0], links.size());
                GboardPatchesSettingsContract.refresh(host);
            });
        } catch (Throwable failure) {
            Log.w(TAG, "Failed to download web page images", failure);
        }
        busy = null;
        GboardPatchesSettingsContract.refresh(host);
    }

    /** Test seam: shows already downloaded images. */
    void show(String pageTitle, List<File> files) {
        title = pageTitle;
        images = files;
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        try {
            Context context = host == null ? null : host.getContext();
            if (context == null) return ui.errorScreen();
            List<File> shown = images;
            boolean idle = busy == null;
            if (idle && shown.isEmpty()) {
                return ui.statusScreen(
                        ui.text(R.string.gboard_patches_custom_stickers_web_empty,
                                "No images found"),
                        ui.text(R.string.gboard_patches_custom_stickers_web_empty_summary, ""));
            }
            List<GboardPatchesSettingsContract.Section> sections = new ArrayList<>();
            if (!shown.isEmpty()) {
                boolean all = selected.size() == shown.size();
                List<GboardPatchesSettingsContract.Row> rows = new ArrayList<>();
                rows.add(new GboardPatchesSettingsContract.ActionRow(
                        all ? ui.text(R.string.gboard_patches_custom_stickers_clear_selection,
                                        "Clear selection")
                                : ui.text(R.string.gboard_patches_custom_stickers_select_all,
                                        "Select all"),
                        "", idle, () -> runSafely("change selection", () -> {
                            if (all) selected.clear(); else selected.addAll(shown);
                            GboardPatchesSettingsContract.refresh(host);
                        })));
                Set<File> picked = new LinkedHashSet<>(selected);
                rows.add(new GboardPatchesSettingsContract.CustomViewRow(viewHost ->
                        GboardCustomStickersViews.createImagePicker(viewHost.getContext(), shown,
                                picked,
                                ui.text(R.string.gboard_patches_custom_stickers_sticker_item,
                                        "Sticker %1$d"),
                                ui.text(R.string.gboard_patches_custom_stickers_selected,
                                        "Selected"),
                                file -> runSafely("pick web image", () -> {
                                    if (saving) return;
                                    if (!selected.remove(file)) selected.add(file);
                                    GboardPatchesSettingsContract.refresh(host);
                                }))));
                sections.add(new GboardPatchesSettingsContract.Section(
                        String.format(Locale.ROOT, ui.text(
                                R.string.gboard_patches_custom_stickers_selected_count,
                                "%1$d selected"), selected.size()),
                        ui.text(R.string.gboard_patches_custom_stickers_web_rights,
                                "Only import images you have the right to use."),
                        GboardPatchesSettingsContract.SectionStyle.DEFAULT, rows));
            }
            return new GboardPatchesSettingsContract.Screen(
                    ui.entryTitle, ui.headerBadge,
                    ui.text(R.string.gboard_patches_custom_stickers_web_import,
                            "Import from web page"),
                    title, ui.progressBlocks(busy), sections,
                    GboardPatchesSettingsContract.RefreshPolicy.none(),
                    GboardPatchesSettingsContract.PanelStyle.FLAT,
                    new GboardPatchesSettingsContract.CommandRow(
                            ui.text(R.string.gboard_patches_custom_stickers_create,
                                    "Create sticker pack"),
                            "", idle && !selected.isEmpty(),
                            () -> runSafely("name web sticker pack",
                                    () -> askName(host, context))));
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to render web page images", throwable);
            return ui.errorScreen();
        }
    }

    private void askName(GboardPatchesSettingsContract.FeatureHost host, Context context) {
        GboardPatchesSettingsContract.showTextInputDialog(host,
                ui.text(R.string.gboard_patches_custom_stickers_create, "Create sticker pack"),
                ui.text(R.string.gboard_patches_custom_stickers_name_hint, "Pack name"),
                GboardCustomStickersStore.cleanName(title),
                name -> runSafely("save web sticker pack", () -> {
                    if (saving) return;
                    // Page order, not the order they were tapped in.
                    List<File> picked = new ArrayList<>(images);
                    picked.retainAll(selected);
                    saving = true;
                    background(() -> save(host, context, name, picked));
                }));
    }

    void save(GboardPatchesSettingsContract.FeatureHost host, Context context, String name,
            List<File> picked) {
        GboardCustomStickersStore.Pack pack = null;
        int added = 0;
        try {
            pack = GboardCustomStickersStore.createPack(context, name);
            for (int i = 0; i < picked.size(); i++) {
                busy = String.format(Locale.ROOT, ui.text(
                        R.string.gboard_patches_custom_stickers_adding_progress,
                        "Adding stickers: %1$d done"), i);
                GboardPatchesSettingsContract.refresh(host);
                try {
                    GboardCustomStickersStore.addSticker(context, pack.id,
                            Files.readAllBytes(picked.get(i).toPath()));
                    added++;
                } catch (Throwable failure) {
                    Log.w(TAG, "Failed to add web sticker", failure);
                }
            }
            if (added == 0) GboardCustomStickersStore.deletePack(context, pack.id);
        } catch (Throwable failure) {
            Log.w(TAG, "Failed to create web sticker pack", failure);
        }
        busy = null;
        saving = false;
        if (added == 0) {
            ui.showSaveFailed(host);
            GboardPatchesSettingsContract.refresh(host);
            return;
        }
        GboardCustomStickersRuntime.setShownInKeyboard(context, pack.id, true);
        GboardCustomStickersWebPage.clear(context);
        int failed = picked.size() - added;
        GboardPatchesSettingsContract.showMessage(host, failed == 0
                ? String.format(Locale.ROOT, ui.text(
                        R.string.gboard_patches_custom_stickers_added,
                        "%1$d stickers added."), added)
                : String.format(Locale.ROOT, ui.text(
                        R.string.gboard_patches_custom_stickers_add_failed,
                        "%1$d added, %2$d could not be added."), added, failed));
        // Back to the pack list, where the new pack is.
        GboardPatchesSettingsContract.closeFeature(host);
    }

    private static void background(Runnable work) {
        Thread thread = new Thread(work, "GboardStickerWebImport");
        thread.setDaemon(true);
        thread.start();
    }
}

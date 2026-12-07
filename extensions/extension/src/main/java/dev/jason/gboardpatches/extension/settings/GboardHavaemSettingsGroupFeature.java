package dev.jason.gboardpatches.extension.settings;

import android.content.Context;
import java.util.List;
import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.customstickers.GboardCustomStickersSettingsFeature;
import dev.jason.gboardpatches.extension.diagnostics.GboardBugReportSettingsFeature;
import dev.jason.gboardpatches.extension.textexpander.GboardTextExpanderSettingsFeature;
import dev.jason.gboardpatches.extension.vietnamesetone.GboardVietnameseToneSettingsFeature;

/** The features this fork adds, kept apart from the upstream groups. */
public final class GboardHavaemSettingsGroupFeature implements GboardPatchesSettingsContract.Feature {
    private final GboardFeatureGroup delegate;

    public GboardHavaemSettingsGroupFeature(Context context) {
        String title = GboardSettingsText.get(context, R.string.gboard_patches_group_havaem_title);
        String summary = GboardSettingsText.get(context, R.string.gboard_patches_group_havaem_summary);
        delegate = new GboardFeatureGroup(title, summary,
                GboardSettingsText.get(context, R.string.gboard_patches_header_badge), summary,
                GboardSettingsText.get(context, R.string.gboard_patches_group_more_empty_title),
                GboardSettingsText.get(context, R.string.gboard_patches_group_more_empty_summary),
                List.of(new GboardCustomStickersSettingsFeature(context),
                        new GboardTextExpanderSettingsFeature(context),
                        new GboardVietnameseToneSettingsFeature(context),
                        new GboardBugReportSettingsFeature(context)));
    }

    @Override public String getEntryTitle() { return delegate.getEntryTitle(); }
    @Override public String getEntrySummary() { return delegate.getEntrySummary(); }
    @Override public int getEntryIcon() { return GboardPatchesIcons.PERSON; }
    @Override public String getEntryTone() { return "amber"; }
    @Override public boolean isAvailable(Context context) { return delegate.isAvailable(context); }
    @Override public List<GboardPatchesSettingsContract.Feature> getNavigationChildren() { return delegate.getNavigationChildren(); }
    @Override public GboardPatchesSettingsContract.Screen buildScreen(GboardPatchesSettingsContract.FeatureHost host) { return delegate.buildScreen(host); }
}

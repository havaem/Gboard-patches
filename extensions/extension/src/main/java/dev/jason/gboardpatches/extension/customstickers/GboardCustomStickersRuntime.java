package dev.jason.gboardpatches.extension.customstickers;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import dev.jason.gboardpatches.extension.flagsettings.GboardFlagRuntimeContext;
import dev.jason.gboardpatches.extension.keyboard.GboardKeyboardLayoutSettingsGroupFeature;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsActivity;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;
import dev.jason.gboardpatches.extension.R;

/** Adds the user's packs in front of the packs Gboard parsed from its sticker service. */
public final class GboardCustomStickersRuntime {
    private static final String TAG = "GboardPatches";
    static final String PACK_ID_PREFIX = "gboard_patches_custom_stickers_";
    static final String SETTINGS_TILE_ID = "gboard_patches_custom_stickers_settings";

    private GboardCustomStickersRuntime() { }

    /**
     * Whether the pack is in Gboard's "added" sticker packs, the only ones its Stickers header
     * shows. Null when Gboard's sticker store cannot be reached.
     */
    public static Boolean isShownInKeyboard(Context context, String packId) {
        try {
            return favorites(context).contains(PACK_ID_PREFIX + packId);
        } catch (Throwable failure) {
            Log.w(TAG, "Failed to read Gboard sticker favorites", failure);
            return null;
        }
    }

    /** Adds the pack to the front of Gboard's added packs, or removes it. */
    public static boolean setShownInKeyboard(Context context, String packId, boolean shown) {
        try {
            Favorites favorites = favorites(context);
            // The store notifies its listeners even when nothing changes, so skip no-ops.
            if (favorites.contains(PACK_ID_PREFIX + packId) != shown) {
                favorites.update.invoke(favorites.store, PACK_ID_PREFIX + packId, shown, true);
            }
            return true;
        } catch (Throwable failure) {
            Log.w(TAG, "Failed to update Gboard sticker favorites", failure);
            return false;
        }
    }

    private static final class Favorites {
        final Object store;
        final Method list;
        final Method update;

        Favorites(Object store) throws NoSuchMethodException {
            this.store = store;
            list = store.getClass().getMethod("f");
            update = store.getClass().getMethod("g", String.class, boolean.class, boolean.class);
        }

        boolean contains(String id) throws ReflectiveOperationException {
            return ((List<?>) list.invoke(store)).contains(id);
        }
    }

    private static volatile Favorites cachedFavorites;

    /**
     * shortcut: obfuscated Gboard 18.8.3 path hat.b(ctx).get().e.h = the in-memory favorites
     * store (imy over exp_sticker_prefs "favorites"); move to version bindings when porting.
     * Settings and the keyboard share this process, and the store hangs off the hat singleton,
     * so one lookup is reused for the life of the process.
     */
    private static Favorites favorites(Context context) throws ReflectiveOperationException {
        Favorites favorites = cachedFavorites;
        if (favorites != null) return favorites;
        ClassLoader loader = GboardCustomStickersRuntime.class.getClassLoader();
        Class<?> supplierType = Class.forName("hat", false, loader);
        Object supplier = supplierType.getMethod("b", Context.class)
                .invoke(null, context.getApplicationContext());
        Object client = supplierType.getMethod("get").invoke(supplier);
        Object stickerClient = client.getClass().getField("e").get(client);
        favorites = new Favorites(stickerClient.getClass().getField("h").get(stickerClient));
        cachedFavorites = favorites;
        return favorites;
    }

    /** Opens the Custom Stickers settings from the keyboard. */
    public static void openSettings(Context context) {
        context.startActivity(new Intent(context, GboardPatchesSettingsActivity.class)
                .putStringArrayListExtra(GboardPatchesSettingsActivity.EXTRA_NAVIGATION_PATH,
                        new ArrayList<>(List.of(
                                GboardKeyboardLayoutSettingsGroupFeature.class.getName(),
                                GboardCustomStickersSettingsFeature.class.getName())))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    /**
     * Patched in where the sticker panels send a tapped sticker. True when the tap was on the
     * "+" tile and must not be sent; otherwise a tap on one of the user's stickers is counted.
     */
    public static boolean onStickerTapped(Object image) {
        boolean settingsTile = false;
        try {
            // shortcut: obfuscated Gboard 18.8.3 field (Image id); see StickerTypes.
            Object id = image.getClass().getField("h").get(image);
            settingsTile = SETTINGS_TILE_ID.equals(id);
            Context context = GboardFlagRuntimeContext.resolveContext();
            int slash = id == null ? -1 : id.toString().indexOf('/');
            if (settingsTile) {
                if (context != null) openSettings(context);
            } else if (slash > 0 && context != null) {
                GboardCustomStickersStore.recordUse(context, id.toString().substring(0, slash),
                        id.toString().substring(slash + 1));
            }
        } catch (Throwable failure) {
            Log.w(TAG, "Failed to handle a sticker tap", failure);
        }
        return settingsTile;
    }

    /** Patched in where the sticker panels read the recent stickers. */
    public static List<?> prependSettingsTile(List<?> recents) {
        try {
            // Gboard shows its "no recent stickers" message for an empty list.
            if (recents == null || recents.isEmpty()) return recents;
            Context context = GboardFlagRuntimeContext.resolveContext();
            if (context == null || !GboardFlagRuntimeContext.isUserUnlocked(context)) {
                return recents;
            }
            StickerTypes types = StickerTypes.resolve(
                    GboardCustomStickersRuntime.class.getClassLoader());
            Object tile = settingsTile(context, types);
            if (tile == null) return recents;
            List<Object> shown = new ArrayList<>();
            shown.add(tile.getClass().getMethod("t").invoke(tile));
            shown.addAll(recents);
            return shown;
        } catch (Throwable failure) {
            Log.w(TAG, "Failed to add the sticker settings tile", failure);
            return recents;
        }
    }

    /** The "+" shown as the first sticker, or null when it cannot be made. */
    private static Object settingsTile(Context context, StickerTypes types) {
        try {
            return types.newSticker(SETTINGS_TILE_ID,
                    Uri.fromFile(GboardCustomStickersStore.settingsTile(context)),
                    GboardSettingsText.get(context,
                            R.string.gboard_patches_custom_stickers_open_settings),
                    types.copyOf(Collections.emptyList()));
        } catch (Throwable failure) {
            Log.w(TAG, "Failed to make the sticker settings tile", failure);
            return null;
        }
    }

    /** Patched in before the sticker pack parser returns its ImmutableList of packs. */
    public static Object appendCustomPacks(Object stockPacks) {
        try {
            if (!(stockPacks instanceof List)) return stockPacks;
            Context context = GboardFlagRuntimeContext.resolveContext();
            // Files live in credential-encrypted storage, unreadable before the first unlock.
            if (context == null || !GboardFlagRuntimeContext.isUserUnlocked(context)) {
                return stockPacks;
            }
            List<GboardCustomStickersStore.Pack> packs = GboardCustomStickersStore.load(context);
            if (packs.isEmpty()) return stockPacks;
            return merge(context, (List<?>) stockPacks, packs);
        } catch (Throwable failure) {
            Log.w(TAG, "Failed to add custom sticker packs", failure);
            return stockPacks;
        }
    }

    private static Object merge(Context context, List<?> stockPacks,
            List<GboardCustomStickersStore.Pack> packs) throws ReflectiveOperationException {
        StickerTypes types = StickerTypes.resolve(stockPacks.getClass().getClassLoader());
        Object noKeywords = types.copyOf(Collections.emptyList());
        Object tile = settingsTile(context, types);
        List<Object> merged = new ArrayList<>();
        for (GboardCustomStickersStore.Pack pack : packs) {
            List<Object> stickers = new ArrayList<>();
            Uri cover = null;
            for (String fileName : GboardCustomStickersStore.sorted(context, pack).stickers) {
                File file = GboardCustomStickersStore.stickerFile(context, pack.id, fileName);
                if (!file.isFile()) continue;
                Uri uri = Uri.fromFile(file);
                if (cover == null || fileName.equals(pack.cover)) cover = uri;
                stickers.add(types.newSticker(pack.id + "/" + fileName, uri, pack.name, noKeywords));
            }
            // Gboard rejects packs without stickers, so empty packs stay hidden.
            if (cover == null) continue;
            if (tile != null) stickers.add(0, tile);
            merged.add(types.newPack(PACK_ID_PREFIX + pack.id, cover, pack.name,
                    types.copyOf(stickers)));
        }
        if (merged.isEmpty()) return stockPacks;
        merged.addAll(stockPacks);
        return types.copyOf(merged);
    }

    /**
     * shortcut: obfuscated Gboard 18.8.3 names (wyx ImmutableList, hbk StickerPack, hbe Sticker,
     * hbe.t() Sticker to Image, qnz network feature, hbj tab, xri content type); move to version bindings when porting.
     */
    private static final class StickerTypes {
        private static volatile StickerTypes cached;

        private final ClassLoader loader;
        private final Method copyOf;
        private final Constructor<?> stickerConstructor;
        private final Constructor<?> packConstructor;
        private final Object localFeature;
        private final Object stickerTab;
        private final Object stickerContentType;

        private StickerTypes(ClassLoader loader) throws ReflectiveOperationException {
            this.loader = loader;
            Class<?> listType = Class.forName("wyx", false, loader);
            Class<?> featureType = Class.forName("qnz", false, loader);
            Class<?> tabType = Class.forName("hbj", false, loader);
            Class<?> contentType = Class.forName("xri", false, loader);
            copyOf = listType.getDeclaredMethod("n", Collection.class);
            stickerConstructor = Class.forName("hbe", false, loader).getDeclaredConstructor(
                    String.class, Uri.class, String.class, featureType, String.class,
                    contentType, listType);
            packConstructor = Class.forName("hbk", false, loader).getDeclaredConstructor(
                    String.class, Uri.class, String.class, featureType, tabType, String.class,
                    listType, String.class);
            // "Local" network feature: these images never go through the sticker image fetcher.
            localFeature = featureType.getDeclaredField("c").get(null);
            stickerTab = enumConstant(tabType, "STICKER");
            stickerContentType = enumConstant(contentType, "EXPRESSION_STICKER");
        }

        static StickerTypes resolve(ClassLoader loader) throws ReflectiveOperationException {
            StickerTypes types = cached;
            if (types == null || types.loader != loader) {
                types = new StickerTypes(loader);
                cached = types;
            }
            return types;
        }

        Object copyOf(Collection<?> items) throws ReflectiveOperationException {
            return copyOf.invoke(null, items);
        }

        Object newSticker(String id, Uri uri, String description, Object keywords)
                throws ReflectiveOperationException {
            return stickerConstructor.newInstance(id, uri, description, localFeature, "sticker",
                    stickerContentType, keywords);
        }

        Object newPack(String id, Uri cover, String name, Object stickers)
                throws ReflectiveOperationException {
            return packConstructor.newInstance(id, cover, name, localFeature, stickerTab, "",
                    stickers, name);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static Object enumConstant(Class<?> type, String name) {
            return Enum.valueOf((Class) type, name);
        }
    }
}

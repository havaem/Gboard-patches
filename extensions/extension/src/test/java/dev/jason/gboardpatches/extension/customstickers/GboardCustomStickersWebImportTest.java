package dev.jason.gboardpatches.extension.customstickers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsTestHost;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class GboardCustomStickersWebImportTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private boolean closed;
    private final GboardPatchesSettingsTestHost host =
            new GboardPatchesSettingsTestHost(context) {
                @Override public void closeFeature() {
                    closed = true;
                }
            };
    private final GboardCustomStickersWebImportFeature feature =
            new GboardCustomStickersWebImportFeature(new GboardCustomStickersUi(context));

    @Test public void findsTheLinkInPastedText() {
        assertEquals("https://example.com/a?b=1",
                GboardCustomStickersWebPage.linkIn(" Look: http://example.com/a?b=1 \n"));
        assertEquals("https://example.com/a", GboardCustomStickersWebPage.linkIn("example.com/a"));
        for (String bad : new String[] {null, "", "cats", "two words.com",
                "file:///sdcard/a.html", "javascript:alert(1)"}) {
            assertNull(bad, GboardCustomStickersWebPage.linkIn(bad));
        }
    }

    @Test public void readsImagesFromTheScriptResult() {
        String page = "{\"title\":\" Cats \",\"images\":[\"http://a.com/1.png\","
                + "\"https://a.com/1.png\",\"https://a.com/2.png\"]}";
        GboardCustomStickersWebPage parsed =
                GboardCustomStickersWebPage.parse(JSONObject.quote(page));
        assertEquals("Cats", parsed.title);
        assertEquals(List.of("https://a.com/1.png", "https://a.com/2.png"), parsed.images);
        for (String bad : new String[] {null, "null", "\"oops\"", "{"}) {
            assertTrue(GboardCustomStickersWebPage.parse(bad).images.isEmpty());
        }
    }

    @Test public void skipsIconsAndFilesThatAreNotImages() {
        assertTrue(GboardCustomStickersWebPage.isUsable(png(130)));
        assertFalse(GboardCustomStickersWebPage.isUsable(png(16)));
        assertFalse(GboardCustomStickersWebPage.isUsable("<svg/>".getBytes()));
    }

    @Test public void pickedImagesBecomeAPack() throws Exception {
        List<File> files = List.of(file(png(130)), file(png(140)));
        feature.show("Cats", files);
        assertFalse(feature.buildScreen(host).getPrimaryAction().isEnabled());
        ((GboardPatchesSettingsContract.ActionRow) feature.buildScreen(host).getRows().get(0))
                .getAction().run();
        assertTrue(feature.buildScreen(host).getPrimaryAction().isEnabled());

        feature.save(host, context, "Cats", files);
        List<GboardCustomStickersStore.Pack> packs = GboardCustomStickersStore.load(context);
        assertEquals(1, packs.size());
        assertEquals("Cats", packs.get(0).name);
        assertEquals(2, packs.get(0).stickers.size());
        assertTrue(closed);
    }

    @Test public void leavesNoEmptyPackWhenNothingCouldBeAdded() throws Exception {
        feature.save(host, context, "Cats", List.of(file("broken".getBytes())));
        assertTrue(GboardCustomStickersStore.load(context).isEmpty());
        assertFalse(closed);
    }

    private static byte[] png(int size) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.PNG, 100, output);
        return output.toByteArray();
    }

    private static File file(byte[] data) throws Exception {
        File file = File.createTempFile("web", null);
        file.deleteOnExit();
        Files.write(file.toPath(), data);
        return file;
    }
}

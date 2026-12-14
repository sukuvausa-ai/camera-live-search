package com.textfinder.app;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.SystemClock;
import android.view.ViewGroup;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.SeekBar;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.GrantPermissionRule;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.pressBackUnconditionally;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.swipeRight;
import static androidx.test.espresso.action.ViewActions.swipeLeft;
import static androidx.test.espresso.action.ViewActions.doubleClick;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.allOf;

@RunWith(AndroidJUnit4.class)
public class TextFinderTest {
    @Rule public GrantPermissionRule permission = GrantPermissionRule.grant(Manifest.permission.CAMERA);

    private static Bitmap fixture() {
        Bitmap bitmap = Bitmap.createBitmap(1200, 1000, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(68);
        canvas.drawText("Tide", 80, 170, paint);
        canvas.drawText("Gain", 470, 170, paint);
        canvas.drawText("TIDE", 820, 170, paint);
        paint.setTextSize(44);
        canvas.drawText("FLIGHT       DESTINATION      GATE", 80, 470, paint);
        canvas.drawText("AA 123       CHICAGO          B12", 80, 580, paint);
        canvas.drawText("BA 456       LONDON           C04", 80, 690, paint);
        canvas.drawText("AA 1234      DALLAS           A05", 80, 800, paint);
        canvas.drawText("SAN DIEGO", 80, 910, paint);
        return bitmap;
    }

    private static Text recognize(Bitmap bitmap) throws Exception {
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try { return Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)), 30, TimeUnit.SECONDS); }
        finally { recognizer.close(); }
    }

    @Test public void liveFlightBoardRefinementFinds1037WithoutChangingDigits() throws Exception {
        Bitmap bitmap;
        try (var input = InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("live-flight-board.png")) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inMutable = true;
            bitmap = BitmapFactory.decodeStream(input, null, options);
        }
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            Text text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)), 30, TimeUnit.SECONDS);
            List<Recognition.Match> found = Recognition.find(text, "1037");
            if (found.isEmpty()) found = NumericRefiner.refine(bitmap, NumericRefiner.candidates(text, "1037"), "1037", recognizer);
            assertEquals("The actual saved live board must yield one 1037 match", 1, found.size());
            assertEquals("1037", TextMatcher.normalize(found.get(0).text));
            assertFalse(found.get(0).similar);
            assertTrue("Box must be on the Cape Air 1037 row", RectF.intersects(found.get(0).box, new RectF(340, 1200, 530, 1400)));
            List<Recognition.Match> matches = found;
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                OverlayView overlay = new OverlayView(InstrumentationRegistry.getInstrumentation().getTargetContext());
                overlay.layout(0, 0, bitmap.getWidth(), bitmap.getHeight());
                overlay.show(matches);
                overlay.draw(new Canvas(bitmap));
            });
            File result = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir(null), "live-fixed-overlay.png");
            try (FileOutputStream out = new FileOutputStream(result)) { bitmap.compress(Bitmap.CompressFormat.PNG, 100, out); }
        } finally { recognizer.close(); bitmap.recycle(); }
    }

    @Test public void numericRefinementDoesNotAccept1307OrOtherWrongNumbers() throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap); canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK); paint.setTextSize(80); paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        canvas.drawText("1307", 100, 120, paint);
        canvas.drawText("1038", 100, 290, paint);
        canvas.drawText("1097", 100, 460, paint);
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            Text text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)), 30, TimeUnit.SECONDS);
            assertTrue(text.getText(), Recognition.find(text, "1037").isEmpty());
            assertTrue("A new reading must not invent the requested number",
                    NumericRefiner.refine(bitmap, NumericRefiner.candidates(text, "1037"), "1037", recognizer).isEmpty());
        } finally { recognizer.close(); bitmap.recycle(); }
    }

    @Test public void bundledOcrFindsProductsFlightsAndSimilarCityNames() throws Exception {
        Bitmap fixture = fixture();
        try {
            Text text = recognize(fixture);
            assertEquals(text.getText(), 2, Recognition.find(text, "tide").size());
            List<Recognition.Match> flights = Recognition.find(text, "AA123");
            assertEquals(text.getText(), 1, flights.size());
            assertFalse("AA123 is an equivalent match", flights.get(0).similar);
            RectF box = flights.get(0).box;
            assertTrue("Flight box must be on the AA123 row", box.top > 510 && box.bottom < 620);
            assertTrue("Box must exclude destination and gate", box.right < 350);
            assertTrue(Recognition.find(text, "unlisted product").isEmpty());
            List<Recognition.Match> city = Recognition.find(text, "sandiego");
            assertEquals(text.getText(), 1, city.size());
            assertFalse(city.get(0).similar);
            List<Recognition.Match> typo = Recognition.find(text, "San Digo");
            assertEquals(text.getText(), 1, typo.size());
            assertTrue("A close spelling must be labeled similar", typo.get(0).similar);
            assertTrue(ReferenceReader.choices(text).contains("AA 123"));
        } finally { fixture.recycle(); }
    }

    @Test public void blankFrameDoesNotInventMatches() throws Exception {
        Bitmap blank = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888);
        blank.eraseColor(Color.BLACK);
        try {
            Text text = recognize(blank);
            assertTrue(Recognition.find(text, "Tide").isEmpty());
            assertTrue(ReferenceReader.choices(text).isEmpty());
        } finally { blank.recycle(); }
    }

    @Test public void recognizedBoxesRenderAtTextAndExpire() throws Exception {
        Bitmap fixture = fixture();
        List<Recognition.Match> matches = Recognition.find(recognize(fixture), "AA123");
        AtomicReference<OverlayView> reference = new AtomicReference<>();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
        scenario.onActivity(activity -> {
            OverlayView view = new OverlayView(activity);
            ((ViewGroup) activity.getWindow().getDecorView()).addView(view, new ViewGroup.LayoutParams(1200, 1000));
            view.layout(0, 0, 1200, 1000);
            view.show(matches);
            view.draw(new Canvas(fixture));
            reference.set(view);
            assertEquals(1, view.matchCount());
        });
        File image = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir(null), "ocr-overlay-test.png");
        try (FileOutputStream out = new FileOutputStream(image)) { fixture.compress(Bitmap.CompressFormat.PNG, 100, out); }
        SystemClock.sleep(1000);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> assertEquals(0, reference.get().matchCount()));
        }
        fixture.recycle();
    }

    @Test public void cameraSearchPausesAndResumesWithoutOldBoxes() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> { activity.search.setText("Tide"); activity.submitSearch(); });
            awaitFrames(scenario, 3);
            AtomicReference<CameraEngine> previous = new AtomicReference<>();
            scenario.onActivity(activity -> previous.set(activity.engine));
            scenario.moveToState(Lifecycle.State.CREATED);
            SystemClock.sleep(500);
            scenario.onActivity(activity -> { assertNull(activity.engine); assertEquals(0, activity.overlay.matchCount()); });
            int stopped = previous.get().analyzedFrames;
            SystemClock.sleep(400);
            assertEquals(stopped, previous.get().analyzedFrames);
            scenario.moveToState(Lifecycle.State.RESUMED);
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> { assertNotSame(previous.get(), activity.engine); assertEquals("Tide", activity.search.getText().toString()); });
            scenario.recreate();
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> assertEquals("Tide", activity.search.getText().toString()));
        }
    }

    @Test public void textEntryStaysPortraitAcrossRecreation() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription("Camera Live Search logo")).check(matches(isDisplayed()));
            onView(withText(R.string.app_name)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> {
                assertEquals(Configuration.ORIENTATION_PORTRAIT, activity.getResources().getConfiguration().orientation);
                assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activity.getRequestedOrientation());
                assertFalse("Entry screen must have no camera preview", activity.preview.isShown());
                assertNull("Camera must be off before Search", activity.engine);
                assertTrue(activity.search.isShown());
                assertTrue(activity.search.getWidth() > 80);
                assertEquals("Entry has Search, Photo search, and gallery", 3, visibleButtons(activity.getWindow().getDecorView()));
                activity.search.setText("AA123");
            });
            onView(withContentDescription("Switch to landscape")).check(matches(not(isDisplayed())));
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertEquals(Configuration.ORIENTATION_PORTRAIT, activity.getResources().getConfiguration().orientation);
                assertEquals("AA123", activity.search.getText().toString());
                activity.submitSearch();
            });
            awaitFrames(scenario, 2);
        }
    }

    @Test public void bundledOcrMatches1037SeparatorsButNot1307OrOtherDigits() throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK); paint.setTextSize(66);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        String[] lines = {"1037", "10-37", "10 37", "1-037", "1 037", "1307", "1038", "103"};
        for (int i = 0; i < lines.length; i++) canvas.drawText(lines[i], 100, 100 + 100 * i, paint);
        try {
            Text text = recognize(bitmap);
            for (String query : new String[]{"1037", "10-37", "10 37", "1-037", "1 037"}) {
                List<Recognition.Match> hits = Recognition.find(text, query);
                assertEquals(text.getText(), 5, hits.size());
                for (Recognition.Match hit : hits) {
                    assertEquals("1037", TextMatcher.normalize(hit.text));
                    assertFalse(hit.similar);
                    assertTrue("Only the first five rows can match", hit.box.bottom < 550);
                }
            }
        } finally { bitmap.recycle(); }
    }

    @Test public void searchOpensFullscreenAndBottomBackRestoresSearchView() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                assertFalse(activity.preview.isShown());
                assertNull(activity.engine);
                activity.search.setText("Tide");
            });
            onView(withText("Search")).perform(click());
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> {
                assertFalse("Search controls must hide in fullscreen", activity.search.isShown());
                assertTrue("Search must show the camera", activity.preview.isShown());
                assertEquals("Camera has Back, flashlight, rotate, capture, and gallery icons", 5,
                        visibleButtons(activity.getWindow().getDecorView()));
                ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
                assertEquals("Preview must fill screen width", decor.getWidth(), activity.preview.getWidth());
                assertEquals("Preview must fill screen height", decor.getHeight(), activity.preview.getHeight());
            });
            onView(withContentDescription("Back to search view")).check((view, error) -> {
                if (error != null) throw error;
                int[] position = new int[2]; view.getLocationOnScreen(position);
                ViewGroup decor = (ViewGroup) view.getRootView();
                assertEquals("Back button must be horizontally centered", decor.getWidth() / 2,
                        position[0] + view.getWidth() / 2, 2);
                assertTrue("Back button must be near bottom", position[1] > decor.getHeight() * .8f);
            });
            scenario.recreate();
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> assertFalse("Fullscreen survives recreation", activity.search.isShown()));
            onView(withContentDescription("Back to search view")).perform(click());
            scenario.onActivity(activity -> {
                assertTrue("Back restores search controls", activity.search.isShown());
                assertEquals("Tide", activity.search.getText().toString());
                assertFalse("Back hides the preview", activity.preview.isShown());
                assertNull("Back releases the camera", activity.engine);
            });
            onView(withText("Search")).perform(click());
            scenario.onActivity(activity -> activity.getOnBackPressedDispatcher().onBackPressed());
            scenario.onActivity(activity -> assertTrue("Android Back also restores setup", activity.search.isShown()));
        }
    }

    @Test public void zoomSeekBarChangesRealCameraZoomAndReflectsCameraUpdates() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> { activity.search.setText("Tide"); activity.submitSearch(); });
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> {
                androidx.camera.core.ZoomState zoom = activity.engine.controller.getZoomState().getValue();
                assertEquals("Camera starts at the widest supported zoom up to 0.5×",
                        Math.max(.5f, zoom.getMinZoomRatio()), zoom.getZoomRatio(), .02f);
                android.util.Log.i("CameraLiveSearchTest", "minZoom=" + zoom.getMinZoomRatio()
                        + " maxZoom=" + zoom.getMaxZoomRatio() + " defaultZoom=" + zoom.getZoomRatio());
            });
            onView(withContentDescription("Camera zoom")).perform(swipeRight());
            AtomicReference<Float> level = new AtomicReference<>(0f);
            long limit = SystemClock.uptimeMillis() + 5000;
            while (SystemClock.uptimeMillis() < limit) {
                scenario.onActivity(activity -> level.set(activity.engine.controller.getZoomState().getValue().getLinearZoom()));
                if (level.get() > .75f) break;
                SystemClock.sleep(100);
            }
            assertTrue("Dragging the slider must zoom the real camera", level.get() > .75f);
            scenario.onActivity(activity -> activity.engine.zoom(1f));
            limit = SystemClock.uptimeMillis() + 5000;
            AtomicReference<Float> ratio = new AtomicReference<>(0f);
            while (SystemClock.uptimeMillis() < limit) {
                scenario.onActivity(activity -> ratio.set(activity.engine.controller.getZoomState().getValue().getZoomRatio()));
                if (Math.abs(ratio.get() - 1f) < .01f) break;
                SystemClock.sleep(100);
            }
            assertEquals(1f, ratio.get(), .01f);
            AtomicInteger expectedProgress = new AtomicInteger();
            scenario.onActivity(activity -> expectedProgress.set(Math.round(
                    activity.engine.controller.getZoomState().getValue().getLinearZoom() * 1000)));
            onView(withContentDescription("Camera zoom")).check((view, error) -> {
                if (error != null) throw error;
                SeekBar slider = (SeekBar) view;
                assertEquals("Camera changes must update the slider", expectedProgress.get(), slider.getProgress());
            });
        }
    }

    @Test public void referencePhotoOffersCaptureAndLoadAndStartsFlightSearch() throws Exception {
        File file = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(), "test-ticket.png");
        Bitmap image = fixture();
        try (FileOutputStream out = new FileOutputStream(file)) { image.compress(Bitmap.CompressFormat.PNG, 100, out); }
        image.recycle();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withText("Photo search")).perform(click());
            onView(withText("Take photo")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("Load photo")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("Cancel")).inRoot(isDialog()).perform(click());
            scenario.onActivity(activity -> activity.readPhoto(Uri.fromFile(file), file));
            long limit = SystemClock.uptimeMillis() + 20000;
            while (true) {
                try {
                    onView(withText("Find in camera")).inRoot(isDialog()).check(matches(isDisplayed()));
                    break;
                } catch (androidx.test.espresso.NoMatchingViewException | androidx.test.espresso.NoMatchingRootException error) {
                    if (SystemClock.uptimeMillis() >= limit) throw error;
                    SystemClock.sleep(200);
                }
            }
            onData(is("AA 123")).inRoot(isDialog()).perform(click());
            onView(withText("Find in camera")).inRoot(isDialog()).perform(click());
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> {
                assertEquals("AA 123", activity.search.getText().toString());
                assertFalse(activity.search.isShown());
            });
            assertFalse("Temporary ticket photo must be deleted", file.exists());
        }
    }

    @Test public void splashShowsLogoAndFullNameThenOpensEntry() throws Exception {
        try (ActivityScenario<SplashActivity> scenario = ActivityScenario.launch(SplashActivity.class)) {
            scenario.onActivity(activity -> {
                View decor = activity.getWindow().getDecorView();
                Bitmap screenshot = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
                decor.draw(new Canvas(screenshot));
                File file = new File(activity.getExternalFilesDir(null), "splash-test.png");
                try (FileOutputStream out = new FileOutputStream(file)) { screenshot.compress(Bitmap.CompressFormat.PNG, 100, out); }
                catch (java.io.IOException error) { throw new AssertionError(error); }
                finally { screenshot.recycle(); }
            });
            onView(withContentDescription("Camera Live Search logo")).check(matches(isDisplayed()));
            onView(withText(R.string.splash_author)).check(matches(isDisplayed()));
            SystemClock.sleep(1600);
            onView(withText("Search")).check(matches(isDisplayed()));
            onView(withText("Photo search")).check(matches(isDisplayed()));
            pressBackUnconditionally();
            onView(withText("Exit")).inRoot(isDialog()).perform(click());
        }
    }

    @Test public void orientationButtonSwitchesBothWaysDuringFullscreenSearch() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitOrientation(scenario, Configuration.ORIENTATION_PORTRAIT);
            onView(withContentDescription("Switch to landscape")).check(matches(not(isDisplayed())));
            scenario.onActivity(activity -> { activity.search.setText("San Diego"); activity.submitSearch(); });
            awaitFrames(scenario, 2);
            onView(withContentDescription("Switch to landscape")).perform(click());
            awaitOrientation(scenario, Configuration.ORIENTATION_LANDSCAPE);
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> {
                assertFalse("Rotation must keep fullscreen search", activity.search.isShown());
                assertEquals("San Diego", activity.search.getText().toString());
                assertTrue("Landscape preview must be wide", activity.preview.getWidth() > activity.preview.getHeight());
            });
            onView(withContentDescription("Back to search view")).check(matches(isDisplayed()));
            onView(withContentDescription("Camera zoom")).check(matches(isDisplayed()));
            scenario.recreate();
            awaitOrientation(scenario, Configuration.ORIENTATION_LANDSCAPE);
            awaitFrames(scenario, 2);
            onView(withContentDescription("Back to search view")).perform(click());
            awaitOrientation(scenario, Configuration.ORIENTATION_PORTRAIT);
            scenario.onActivity(activity -> {
                assertTrue("Back from landscape must restore portrait entry", activity.search.isShown());
                assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activity.getRequestedOrientation());
                assertEquals("San Diego", activity.search.getText().toString());
            });
            onView(withContentDescription("Switch to landscape")).check(matches(not(isDisplayed())));
            onView(withText("Search")).perform(click());
            awaitOrientation(scenario, Configuration.ORIENTATION_LANDSCAPE);
            awaitFrames(scenario, 2);
            onView(withContentDescription("Switch to portrait")).perform(click());
            awaitOrientation(scenario, Configuration.ORIENTATION_PORTRAIT);
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> {
                assertFalse("Switching back must keep fullscreen search", activity.search.isShown());
                assertEquals("San Diego", activity.search.getText().toString());
                assertTrue("Portrait preview must be tall", activity.preview.getHeight() > activity.preview.getWidth());
            });
            onView(withContentDescription("Switch to landscape")).perform(click());
            awaitOrientation(scenario, Configuration.ORIENTATION_LANDSCAPE);
            awaitFrames(scenario, 2);
            scenario.onActivity(activity -> activity.getOnBackPressedDispatcher().onBackPressed());
            awaitOrientation(scenario, Configuration.ORIENTATION_PORTRAIT);
            scenario.onActivity(activity -> {
                assertTrue("Android Back from landscape must also restore portrait entry", activity.search.isShown());
                assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activity.getRequestedOrientation());
                assertEquals("San Diego", activity.search.getText().toString());
            });
        }
    }

    private static void awaitOrientation(ActivityScenario<MainActivity> scenario, int expected) throws Exception {
        long limit = SystemClock.uptimeMillis() + 10000;
        AtomicInteger orientation = new AtomicInteger();
        while (SystemClock.uptimeMillis() < limit) {
            scenario.onActivity(activity -> orientation.set(activity.getResources().getConfiguration().orientation));
            if (orientation.get() == expected) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                return;
            }
            SystemClock.sleep(100);
        }
        fail("Requested screen orientation did not become active");
    }

    private static void awaitFrames(ActivityScenario<MainActivity> scenario, int expected) throws Exception {
        long limit = SystemClock.uptimeMillis() + 25000;
        AtomicInteger count = new AtomicInteger();
        AtomicReference<String> status = new AtomicReference<>();
        while (SystemClock.uptimeMillis() < limit) {
            scenario.onActivity(activity -> {
                count.set(activity.engine == null ? 0 : activity.engine.analyzedFrames);
                status.set(activity.lastCameraError);
            });
            if (count.get() >= expected) return;
            SystemClock.sleep(250);
        }
        fail("Camera did not deliver OCR frames: " + status.get());
    }

    private static int visibleButtons(View view) {
        if (!view.isShown()) return 0;
        int count = view instanceof Button || view instanceof ImageButton ? 1 : 0;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) count += visibleButtons(group.getChildAt(i));
        }
        return count;
    }

    @Test public void mainMenuBackAsksBeforeExitingAndCancelPreservesText() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> activity.search.setText("San Diego"));
            pressBackUnconditionally();
            onView(withText("Exit Camera Live Search?")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("Cancel")).inRoot(isDialog()).perform(click());
            scenario.onActivity(activity -> {
                assertEquals("San Diego", activity.search.getText().toString());
                assertTrue(activity.search.isShown()); assertNull(activity.engine);
            });
            pressBackUnconditionally();
            onView(withText("Exit")).inRoot(isDialog()).perform(click());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            long limit = SystemClock.uptimeMillis() + 5000;
            while (scenario.getState() != Lifecycle.State.DESTROYED && SystemClock.uptimeMillis() < limit) SystemClock.sleep(100);
            assertEquals(Lifecycle.State.DESTROYED, scenario.getState());
        }
    }

    @Test public void flashlightIconControlsRealTorch() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> { activity.search.setText("Tide"); activity.submitSearch(); });
            awaitFrames(scenario, 2);
            AtomicReference<Boolean> hasFlash = new AtomicReference<>(false);
            scenario.onActivity(activity -> hasFlash.set(activity.engine.controller.getCameraInfo().hasFlashUnit()));
            org.junit.Assume.assumeTrue("Device has no flashlight", hasFlash.get());
            onView(withContentDescription("Turn flashlight on")).perform(click());
            awaitTorch(scenario, androidx.camera.core.TorchState.ON);
            onView(withContentDescription("Turn flashlight off")).perform(click());
            awaitTorch(scenario, androidx.camera.core.TorchState.OFF);
        }
    }

    @Test public void captureKeepsOverlayAndZoomAndViewerCanZoomPanAndShare() throws Exception {
        AtomicReference<Uri> saved = new AtomicReference<>();
        AtomicInteger originalWidth = new AtomicInteger(), originalHeight = new AtomicInteger(), borderX = new AtomicInteger();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            try {
                scenario.onActivity(activity -> { activity.search.setText("Tide"); activity.submitSearch(); });
                awaitFrames(scenario, 2);
                scenario.onActivity(activity -> activity.engine.zoom(2f));
                SystemClock.sleep(500);
                scenario.onActivity(activity -> {
                    assertEquals(2f, activity.engine.controller.getZoomState().getValue().getZoomRatio(), .02f);
                    activity.engine.setQuery("");
                    originalWidth.set(activity.preview.getWidth()); originalHeight.set(activity.preview.getHeight());
                    borderX.set(Math.round(120 - 5 * activity.getResources().getDisplayMetrics().density));
                    activity.overlay.show(java.util.Collections.singletonList(new Recognition.Match(new RectF(120, 260, 400, 340), "Tide", false)));
                });
                onView(withContentDescription("Capture with overlays")).perform(click());
                long deadline = SystemClock.uptimeMillis() + 15000;
                while (SystemClock.uptimeMillis() < deadline && saved.get() == null) {
                    scenario.onActivity(activity -> saved.set(activity.lastCapturedUri));
                    if (saved.get() == null) SystemClock.sleep(100);
                }
                assertNotNull("Capture must save an image", saved.get());
                Bitmap bitmap;
                try (var input = InstrumentationRegistry.getInstrumentation().getTargetContext().getContentResolver().openInputStream(saved.get())) {
                    bitmap = BitmapFactory.decodeStream(input);
                }
                assertNotNull(bitmap);
                assertEquals(originalWidth.get(), bitmap.getWidth());
                assertTrue("Image must include a branding footer", bitmap.getHeight() > originalHeight.get());
                int pixel = bitmap.getPixel(borderX.get(), 300);
                assertTrue("Visible mint overlay must be captured at its original coordinates",
                        Color.green(pixel) > Color.red(pixel) + 35 && Color.green(pixel) > Color.blue(pixel) + 15);
                bitmap.recycle();
                deadline = SystemClock.uptimeMillis() + 10000;
                while (true) {
                    try {
                        onView(withContentDescription("Share image")).check(matches(androidx.test.espresso.matcher.ViewMatchers.isEnabled()));
                        break;
                    } catch (AssertionError | androidx.test.espresso.NoMatchingViewException error) {
                        if (SystemClock.uptimeMillis() >= deadline) throw error;
                        SystemClock.sleep(100);
                    }
                }
                String imageDescription = "Captured image. Pinch to zoom, drag to pan, or double tap to zoom.";
                onView(withContentDescription(imageDescription)).perform(doubleClick());
                AtomicReference<Float> translation = new AtomicReference<>();
                onView(withContentDescription(imageDescription)).check((view, error) -> {
                    if (error != null) throw error;
                    ZoomImageView image = (ZoomImageView) view;
                    assertTrue("Captured image must zoom", image.zoomFactor() > 1.5f);
                    float[] values = new float[9]; image.getImageMatrix().getValues(values);
                    translation.set(values[android.graphics.Matrix.MTRANS_X]);
                });
                onView(withContentDescription(imageDescription)).perform(swipeLeft());
                onView(withContentDescription(imageDescription)).check((view, error) -> {
                    if (error != null) throw error;
                    float[] values = new float[9]; ((ZoomImageView) view).getImageMatrix().getValues(values);
                    assertTrue("Zoomed image must pan", Math.abs(translation.get() - values[android.graphics.Matrix.MTRANS_X]) > 1);
                });
                Intent share = PhotoViewerActivity.shareIntent(InstrumentationRegistry.getInstrumentation().getTargetContext(), saved.get());
                assertEquals(Intent.ACTION_SEND, share.getAction());
                assertEquals("image/jpeg", share.getType());
                assertEquals("Camera Live Search\nSuresh Kumar Varadachari", share.getStringExtra(Intent.EXTRA_TEXT));
                assertEquals(saved.get(), share.getParcelableExtra(Intent.EXTRA_STREAM));
                assertEquals(saved.get(), share.getClipData().getItemAt(0).getUri());
                assertTrue((share.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
                Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
                Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(new IntentFilter(Intent.ACTION_CHOOSER),
                        new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true);
                try {
                    onView(withContentDescription("Share image")).perform(click());
                    assertTrue("Share icon must open Android's chooser", monitor.getHits() >= 1);
                } finally { instrumentation.removeMonitor(monitor); }
                onView(withContentDescription("Back to camera")).perform(click());
                awaitFrames(scenario, 2);
                scenario.onActivity(activity -> assertEquals("Camera zoom should survive image review", 2f,
                        activity.engine.controller.getZoomState().getValue().getZoomRatio(), .02f));
            } finally {
                if (saved.get() != null) InstrumentationRegistry.getInstrumentation().getTargetContext().getContentResolver().delete(saved.get(), null, null);
            }
        }
    }

    private static void awaitTorch(ActivityScenario<MainActivity> scenario, int expected) throws Exception {
        AtomicInteger state = new AtomicInteger(-1);
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (SystemClock.uptimeMillis() < deadline) {
            scenario.onActivity(activity -> {
                Integer value = activity.engine.controller.getTorchState().getValue();
                state.set(value == null ? -1 : value);
            });
            if (state.get() == expected) return;
            SystemClock.sleep(100);
        }
        assertEquals("Flashlight did not reach requested state", expected, state.get());
    }

    @Test public void galleryIconOpensSelectedPhotoForViewingAndReturnsToMenu() throws Exception {
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File folder = new File(context.getCacheDir(), "reference");
        assertTrue(folder.exists() || folder.mkdirs());
        File file = new File(folder, "test-gallery.png");
        Bitmap bitmap = fixture();
        try (FileOutputStream out = new FileOutputStream(file)) { bitmap.compress(Bitmap.CompressFormat.PNG, 100, out); }
        bitmap.recycle();
        Uri uri = androidx.core.content.FileProvider.getUriForFile(context, context.getPackageName() + ".files", file);
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent selected = new Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        IntentFilter pickerFilter = new IntentFilter(Intent.ACTION_GET_CONTENT);
        pickerFilter.addCategory(Intent.CATEGORY_OPENABLE);
        pickerFilter.addDataType("image/*");
        Instrumentation.ActivityMonitor picker = instrumentation.addMonitor(pickerFilter,
                new Instrumentation.ActivityResult(Activity.RESULT_OK, selected), true);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<Boolean> hasPrevious = new AtomicReference<>(false);
            scenario.onActivity(activity -> { activity.search.setText("San Diego"); hasPrevious.set(activity.lastCapturedUri != null); });
            onView(allOf(withContentDescription("Open gallery"), isDisplayed())).perform(click());
            scenario.onActivity(activity -> hasPrevious.set(activity.lastCapturedUri != null));
            if (hasPrevious.get()) onView(withText("Choose picture")).inRoot(isDialog()).perform(click());
            assertTrue("Gallery icon must launch the photo picker", picker.getHits() >= 1);
            onView(withContentDescription("Back to main menu")).check(matches(isDisplayed()));
            onView(withText("Image viewer")).check(matches(isDisplayed()));
            onView(withContentDescription("Back to main menu")).perform(click());
            scenario.onActivity(activity -> {
                assertTrue(activity.search.isShown()); assertNull(activity.engine);
                assertEquals("San Diego", activity.search.getText().toString());
            });
        } finally { instrumentation.removeMonitor(picker); file.delete(); }
    }
}

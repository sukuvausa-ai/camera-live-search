package com.textfinder.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import androidx.core.content.ContextCompat;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Re-read nearby numeric candidates from their pixels; never accept an approximate number. */
final class NumericRefiner {
    interface Listener { void onRefined(List<Recognition.Match> matches); }
    static final class Candidate {
        final RectF box;
        final int distance;
        Candidate(RectF box, int distance) { this.box = new RectF(box); this.distance = distance; }
    }
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Executor main;
    private final Listener listener;
    private final TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private volatile boolean active = true, busy;
    private volatile int generation;
    private long lastAttempt;

    NumericRefiner(Context context, Listener listener) {
        this.listener = listener;
        main = ContextCompat.getMainExecutor(context);
    }

    boolean canStart() { return active && !busy && SystemClock.uptimeMillis() - lastAttempt >= 700; }
    void invalidate() { generation++; lastAttempt = 0; }

    void submit(Bitmap frame, List<Candidate> candidates, String query) {
        if (!canStart()) { frame.recycle(); return; }
        busy = true;
        lastAttempt = SystemClock.uptimeMillis();
        int version = generation;
        worker.execute(() -> {
            List<Recognition.Match> found = new ArrayList<>();
            try { found = refine(frame, candidates, query, recognizer); }
            catch (Exception ignored) { }
            finally { frame.recycle(); busy = false; }
            List<Recognition.Match> result = found;
            main.execute(() -> { if (active && version == generation) listener.onRefined(result); });
        });
    }

    static boolean numeric(String query) { return query.codePoints().anyMatch(Character::isDigit); }

    static List<Candidate> candidates(Text text, String query) {
        String target = TextMatcher.normalize(query);
        List<Candidate> found = new ArrayList<>();
        if (!numeric(target)) return found;
        for (Text.TextBlock block : text.getTextBlocks()) for (Text.Line line : block.getLines()) {
            List<Text.Element> words = line.getElements();
            for (int first = 0; first < words.size(); first++) {
                StringBuilder joined = new StringBuilder();
                RectF box = new RectF();
                for (int last = first; last < words.size(); last++) {
                    joined.append(TextMatcher.normalize(words.get(last).getText()));
                    Rect bounds = words.get(last).getBoundingBox();
                    if (bounds != null) box.union(new RectF(bounds));
                    if (joined.length() > target.length()) break;
                    if (joined.length() != target.length() || !numeric(joined.toString())) continue;
                    int difference = 0;
                    for (int i = 0; i < target.length(); i++) if (joined.charAt(i) != target.charAt(i)) difference++;
                    if (difference > 0 && difference <= 2 && !box.isEmpty()) found.add(new Candidate(box, difference));
                    break;
                }
            }
        }
        found.sort(Comparator.comparingInt(candidate -> candidate.distance));
        return new ArrayList<>(found.subList(0, Math.min(3, found.size())));
    }

    static List<Recognition.Match> refine(Bitmap frame, List<Candidate> candidates, String query, TextRecognizer recognizer) throws Exception {
        List<Recognition.Match> found = new ArrayList<>();
        for (Candidate candidate : candidates) {
            RectF padded = new RectF(candidate.box);
            padded.inset(-candidate.box.height() * .3f, -candidate.box.height() * .3f);
            Rect crop = new Rect(Math.max(0, (int) Math.floor(padded.left)), Math.max(0, (int) Math.floor(padded.top)),
                    Math.min(frame.getWidth(), (int) Math.ceil(padded.right)), Math.min(frame.getHeight(), (int) Math.ceil(padded.bottom)));
            if (crop.width() < 8 || crop.height() < 8) continue;
            Bitmap region = Bitmap.createBitmap(frame, crop.left, crop.top, crop.width(), crop.height());
            if (region == frame) region = frame.copy(Bitmap.Config.ARGB_8888, false);
            float resize = Math.min(1f, 768f / Math.max(region.getWidth(), region.getHeight()));
            if (resize < 1) {
                Bitmap reduced = Bitmap.createScaledBitmap(region, Math.max(1, Math.round(region.getWidth() * resize)),
                        Math.max(1, Math.round(region.getHeight() * resize)), true);
                region.recycle(); region = reduced;
            }
            Bitmap contrast = contrast(region);
            region.recycle();
            Text firstText = read(recognizer, contrast);
            List<Recognition.Match> first = Recognition.find(firstText, query);
            if (first.isEmpty()) continue;
            // A second scale must independently read the same exact number.
            // Recreate pixels because read() releases the first bitmap after inference.
            Bitmap original = Bitmap.createBitmap(frame, crop.left, crop.top, crop.width(), crop.height());
            if (original == frame) original = frame.copy(Bitmap.Config.ARGB_8888, false);
            Bitmap secondBase = contrast(original);
            original.recycle();
            Bitmap twice = Bitmap.createScaledBitmap(secondBase, Math.max(1, Math.round(secondBase.getWidth() * resize * 2)),
                    Math.max(1, Math.round(secondBase.getHeight() * resize * 2)), true);
            if (twice != secondBase) secondBase.recycle();
            Text secondText = read(recognizer, twice);
            List<Recognition.Match> second = Recognition.find(secondText, query);
            if (second.isEmpty()) continue;
            for (Recognition.Match match : first) {
                RectF mapped = new RectF(crop.left + match.box.left / resize, crop.top + match.box.top / resize,
                        crop.left + match.box.right / resize, crop.top + match.box.bottom / resize);
                boolean agrees = false;
                for (Recognition.Match confirmation : second) {
                    RectF check = new RectF(crop.left + confirmation.box.left / (resize * 2), crop.top + confirmation.box.top / (resize * 2),
                            crop.left + confirmation.box.right / (resize * 2), crop.top + confirmation.box.bottom / (resize * 2));
                    if (RectF.intersects(mapped, check)) { agrees = true; break; }
                }
                if (agrees) found.add(new Recognition.Match(mapped, match.text, false));
            }
        }
        return found;
    }

    private static Text read(TextRecognizer recognizer, Bitmap bitmap) throws Exception {
        Task<Text> task = recognizer.process(InputImage.fromBitmap(bitmap, 0));
        task.addOnCompleteListener(Runnable::run, ignored -> bitmap.recycle());
        return Tasks.await(task, 3, TimeUnit.SECONDS);
    }

    private static Bitmap contrast(Bitmap source) {
        int width = source.getWidth(), height = source.getHeight();
        int[] pixels = new int[width * height];
        source.getPixels(pixels, 0, width, 0, 0, width, height);
        double[] background = new double[3], difference = new double[3];
        int border = 0;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            if (x > 2 && x < width - 3 && y > 2 && y < height - 3) continue;
            int color = pixels[y * width + x];
            background[0] += Color.red(color); background[1] += Color.green(color); background[2] += Color.blue(color); border++;
        }
        for (int c = 0; c < 3; c++) background[c] /= border;
        for (int color : pixels) {
            difference[0] += Math.abs(Color.red(color) - background[0]);
            difference[1] += Math.abs(Color.green(color) - background[1]);
            difference[2] += Math.abs(Color.blue(color) - background[2]);
        }
        double best = Math.max(difference[0], Math.max(difference[1], difference[2]));
        int channel = -1;
        // Prefer background suppression without discarding more than half of the available contrast.
        for (int c = 0; c < 3; c++) if (difference[c] >= best * .5 && (channel < 0 || background[c] < background[channel])) channel = c;
        for (int i = 0; i < pixels.length; i++) {
            int value = channel == 0 ? Color.red(pixels[i]) : channel == 1 ? Color.green(pixels[i]) : Color.blue(pixels[i]);
            pixels[i] = Color.rgb(value, value, value);
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    void close() { active = false; generation++; worker.shutdown(); recognizer.close(); }
}

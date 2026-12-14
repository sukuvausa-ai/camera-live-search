package com.textfinder.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import androidx.core.content.ContextCompat;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads only the selected reference image, without keeping or uploading it. */
final class ReferenceReader {
    interface Listener { void onText(List<String> choices); void onError(String message); }
    private final Context context;
    private final Listener listener;
    private final Executor main;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private final TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private volatile boolean active = true;

    ReferenceReader(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        main = ContextCompat.getMainExecutor(context);
    }

    void read(Uri uri, File temporary) {
        decoder.execute(() -> {
            Bitmap decoded = null;
            try {
                decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri),
                        (imageDecoder, info, source) -> {
                            int longest = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                            if (longest > 2048) {
                                float scale = 2048f / longest;
                                imageDecoder.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * scale)),
                                        Math.max(1, Math.round(info.getSize().getHeight() * scale)));
                            }
                            imageDecoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                if (!active) { decoded.recycle(); if (temporary != null) temporary.delete(); return; }
                Bitmap bitmap = decoded;
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener(main, text -> { if (active) listener.onText(choices(text)); })
                        .addOnFailureListener(main, error -> { if (active) listener.onError("Couldn’t read the photo. Try a sharper image or enter the text."); })
                        .addOnCompleteListener(Runnable::run, task -> {
                            bitmap.recycle();
                            if (temporary != null) temporary.delete();
                        });
            } catch (Exception error) {
                if (decoded != null) decoded.recycle();
                if (temporary != null) temporary.delete();
                main.execute(() -> { if (active) listener.onError("Couldn’t open this photo. Choose another image or enter the text."); });
            }
        });
    }

    static List<String> choices(Text result) {
        LinkedHashSet<String> choices = new LinkedHashSet<>();
        Matcher flights = Pattern.compile("\\b[A-Z]{2,3}[ -]?\\d{1,4}[A-Z]?\\b").matcher(result.getText());
        while (flights.find()) choices.add(flights.group());
        for (Text.TextBlock block : result.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                if (line.getText().length() <= 80 && !TextMatcher.normalize(line.getText()).isEmpty()) choices.add(line.getText());
                for (Text.Element element : line.getElements()) {
                    if (TextMatcher.normalize(element.getText()).length() >= 2) choices.add(element.getText());
                }
            }
        }
        return new ArrayList<>(choices).subList(0, Math.min(120, choices.size()));
    }

    void close() { active = false; recognizer.close(); decoder.shutdown(); }
}

package com.textfinder.app;

import android.graphics.Rect;
import android.graphics.RectF;
import com.google.mlkit.vision.text.Text;
import java.util.ArrayList;
import java.util.List;

final class Recognition {
    static final class Match {
        final RectF box;
        final String text;
        final boolean similar;
        Match(RectF box, String text, boolean similar) {
            this.box = new RectF(box); this.text = text; this.similar = similar;
        }
    }

    static List<Match> find(Text result, String query) {
        List<Match> found = new ArrayList<>();
        for (Text.TextBlock block : result.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                List<Text.Element> elements = line.getElements();
                List<String> words = new ArrayList<>();
                for (Text.Element element : elements) words.add(element.getText());
                for (TextMatcher.Span span : TextMatcher.find(words, query)) {
                    RectF box = new RectF();
                    StringBuilder label = new StringBuilder();
                    for (int i = span.first; i <= span.last; i++) {
                        Rect bounds = elements.get(i).getBoundingBox();
                        if (bounds != null) box.union(new RectF(bounds));
                        if (label.length() > 0) label.append(' ');
                        label.append(words.get(i));
                    }
                    if (!box.isEmpty()) found.add(new Match(box, label.toString(), span.similar));
                }
            }
        }
        return found;
    }

}

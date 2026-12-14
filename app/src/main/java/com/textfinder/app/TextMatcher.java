package com.textfinder.app;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Comparator;

/** Space-insensitive text matching with length-limited spelling/OCR tolerance. */
final class TextMatcher {
    static final class Span {
        final int first, last;
        final boolean similar;
        Span(int first, int last, boolean similar) { this.first = first; this.last = last; this.similar = similar; }
    }

    static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }

    static List<Span> find(List<String> words, String query) {
        List<Span> matches = new ArrayList<>();
        String target = normalize(query);
        if (target.isEmpty()) return matches;
        List<String> normalized = new ArrayList<>();
        for (String word : words) normalized.add(normalize(word));
        boolean[] occupied = new boolean[words.size()];
        // Reserve exact matches first so a nearby approximate span cannot cover them.
        for (int start = 0; start < words.size(); start++) {
            if (normalized.get(start).isEmpty()) continue;
            StringBuilder joined = new StringBuilder();
            for (int end = start; end < words.size(); end++) {
                joined.append(normalized.get(end));
                if (joined.toString().equals(target)) {
                    matches.add(new Span(start, end, false));
                    for (int i = start; i <= end; i++) occupied[i] = true;
                    break;
                }
                if (!target.startsWith(joined.toString()) || joined.length() >= target.length()) break;
            }
        }
        // Numbers and identifiers may differ in separators, never in their digits or order.
        // Reserve fuzzy spelling only for text searches such as product or place names.
        if (target.codePoints().anyMatch(Character::isDigit)) return matches;
        int allowance = target.length() < 3 ? 0 : target.length() <= 5 ? 1 : target.length() <= 10 ? 2 : 3;
        if (allowance == 0) return matches;
        for (int start = 0; start < words.size(); start++) {
            if (occupied[start] || normalized.get(start).isEmpty()) continue;
            StringBuilder joined = new StringBuilder();
            int bestEnd = -1, bestDistance = allowance + 1;
            for (int end = start; end < words.size(); end++) {
                if (occupied[end]) break;
                joined.append(normalized.get(end));
                if (joined.length() > target.length() + allowance) break;
                if (normalized.get(end).isEmpty() || joined.length() < target.length() - allowance) continue;
                int distance = editDistance(joined.toString(), target, allowance);
                if (distance < bestDistance) { bestDistance = distance; bestEnd = end; }
            }
            if (bestEnd >= 0) {
                matches.add(new Span(start, bestEnd, true));
                for (int i = start; i <= bestEnd; i++) occupied[i] = true;
            }
        }
        matches.sort(Comparator.comparingInt(span -> span.first));
        return matches;
    }

    private static int editDistance(String candidate, String target, int limit) {
        int[][] distance = new int[candidate.length() + 1][target.length() + 1];
        for (int i = 0; i <= candidate.length(); i++) distance[i][0] = i;
        for (int j = 0; j <= target.length(); j++) distance[0][j] = j;
        for (int i = 1; i <= candidate.length(); i++) {
            int rowMinimum = distance[i][0];
            for (int j = 1; j <= target.length(); j++) {
                int change = candidate.charAt(i - 1) == target.charAt(j - 1) ? 0 : 1;
                distance[i][j] = Math.min(distance[i - 1][j] + 1,
                        Math.min(distance[i][j - 1] + 1, distance[i - 1][j - 1] + change));
                if (i > 1 && j > 1 && candidate.charAt(i - 1) == target.charAt(j - 2)
                        && candidate.charAt(i - 2) == target.charAt(j - 1)) {
                    distance[i][j] = Math.min(distance[i][j], distance[i - 2][j - 2] + 1);
                }
                rowMinimum = Math.min(rowMinimum, distance[i][j]);
            }
            if (rowMinimum > limit) return limit + 1;
        }
        return distance[candidate.length()][target.length()];
    }
}

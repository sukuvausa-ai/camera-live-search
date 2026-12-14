package com.textfinder.app;

/** Repeat short beeps while fresh camera results contain a match. */
final class MatchFeedback {
    private long lastSound = -1;

    boolean observe(boolean matches, long now) {
        if (!matches) return false;
        if (lastSound < 0 || now - lastSound >= 700) {
            lastSound = now;
            return true;
        }
        return false;
    }

    void reset() { lastSound = -1; }
}

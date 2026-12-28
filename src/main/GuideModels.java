package dev.controlcraft.guide;

import java.util.ArrayList;
import java.util.List;

/**
 * Data models for the Help & Guide Center JSON documentation bundles.
 */
public final class GuideModels {
    private GuideModels() {}

    public static class GuideBundle {
        public String locale = "en_us";
        public String displayName = "English (US)";
        public boolean complete = false;
        public List<GuideChapter> chapters = new ArrayList<>();
    }

    public static class GuideChapter {
        public int number = 1;
        public String id = "";
        public String title = "";
        public String summary = "";
        public String primaryRoute = "";
        public boolean translated = true;
        public List<GuideSection> sections = new ArrayList<>();

        public int countWords() {
            int total = countWordsIn(title) + countWordsIn(summary);
            if (sections != null) {
                for (GuideSection s : sections) {
                    if (s != null) total += s.countWords();
                }
            }
            return total;
        }
    }

    public static class GuideSection {
        public String id = "";
        public String heading = "";
        public String route = "";
        public List<GuideBlock> blocks = new ArrayList<>();

        public int countWords() {
            int total = countWordsIn(heading);
            if (blocks != null) {
                for (GuideBlock b : blocks) {
                    if (b != null) total += countWordsIn(b.text);
                }
            }
            return total;
        }
    }

    public static class GuideBlock {
        /**
         * Supported block types:
         * P (paragraph), H3 (subheading), STEP (numbered step),
         * TIP, WARN, NOTE (callout boxes), CODE (monospace block),
         * DIAGRAM (layout diagram), LINK (interactive deep-link button).
         */
        public String type = "P";
        public String text = "";
        public String route = "";
        public int stepNumber = 0;
    }

    public static int countWordsIn(String s) {
        if (s == null || s.isBlank()) return 0;
        String[] parts = s.trim().split("\\s+");
        int count = 0;
        for (String p : parts) {
            if (!p.isEmpty() && !p.equals("-") && !p.equals("->") && !p.equals("•") && !p.equals("|")) {
                count++;
            }
        }
        return count;
    }
}

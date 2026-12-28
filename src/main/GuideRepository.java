package dev.controlcraft.guide;

import com.google.gson.Gson;
import dev.controlcraft.ControlCraftClient;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lazy-loading cached repository for ControlCraft's 12-chapter Help & Guide Center.
 * Loads master English plus localized overlays, falling back cleanly to English
 * whenever a specific chapter is not yet translated.
 */
public final class GuideRepository {
    private static final Gson GSON = new Gson();
    private static final Map<String, GuideModels.GuideBundle> CACHE = new LinkedHashMap<>();

    private GuideRepository() {}

    public record SearchHit(int chapterNumber, String chapterTitle, String sectionHeading, String snippet, String route) {}

    public static synchronized GuideModels.GuideBundle getMasterEnglish() {
        return loadBundle("en_us");
    }

    public static synchronized GuideModels.GuideBundle getEffectiveBundle() {
        String locale = GuideLocalization.resolveEffectiveLocale();
        GuideModels.GuideBundle master = loadBundle("en_us");
        if ("en_us".equals(locale)) {
            return master;
        }
        GuideModels.GuideBundle localized = loadBundle(locale);
        if (localized == null || localized.chapters == null || localized.chapters.isEmpty()) {
            return master;
        }

        // Merge localized chapters over Master English so missing chapters never disappear
        Map<Integer, GuideModels.GuideChapter> locMap = new LinkedHashMap<>();
        for (GuideModels.GuideChapter c : localized.chapters) {
            if (c != null) locMap.put(c.number, c);
        }

        GuideModels.GuideBundle merged = new GuideModels.GuideBundle();
        merged.locale = localized.locale;
        merged.displayName = localized.displayName;
        merged.complete = true;
        for (GuideModels.GuideChapter eng : master.chapters) {
            GuideModels.GuideChapter hit = locMap.get(eng.number);
            if (hit != null && hit.translated && hit.sections != null && !hit.sections.isEmpty()) {
                merged.chapters.add(hit);
            } else {
                GuideModels.GuideChapter fb = new GuideModels.GuideChapter();
                fb.number = eng.number;
                fb.id = eng.id;
                fb.title = eng.title;
                fb.summary = eng.summary;
                fb.primaryRoute = eng.primaryRoute;
                fb.translated = false; // triggers inline fallback notice banner
                fb.sections = eng.sections;
                merged.chapters.add(fb);
                merged.complete = false;
            }
        }
        return merged;
    }

    public static synchronized void clearCache() {
        CACHE.clear();
    }

    public static int getMasterWordCount() {
        GuideModels.GuideBundle master = getMasterEnglish();
        int total = 0;
        if (master != null && master.chapters != null) {
            for (GuideModels.GuideChapter c : master.chapters) {
                if (c != null) total += c.countWords();
            }
        }
        return total;
    }

    public static List<SearchHit> search(String query) {
        if (query == null || query.isBlank()) return List.of();
        String q = query.toLowerCase(Locale.ROOT).trim();
        GuideModels.GuideBundle bundle = getEffectiveBundle();
        List<SearchHit> hits = new ArrayList<>();
        for (GuideModels.GuideChapter ch : bundle.chapters) {
            if (ch.title.toLowerCase(Locale.ROOT).contains(q) || ch.summary.toLowerCase(Locale.ROOT).contains(q)) {
                hits.add(new SearchHit(ch.number, ch.title, "Chapter Overview", ch.summary, ch.primaryRoute));
            }
            for (GuideModels.GuideSection sec : ch.sections) {
                if (sec.heading.toLowerCase(Locale.ROOT).contains(q)) {
                    String preview = sec.blocks.isEmpty() ? "" : sec.blocks.get(0).text;
                    hits.add(new SearchHit(ch.number, ch.title, sec.heading, shorten(preview, 96), sec.route));
                    continue;
                }
                for (GuideModels.GuideBlock b : sec.blocks) {
                    if (b.text != null && b.text.toLowerCase(Locale.ROOT).contains(q)) {
                        String route = (b.route != null && !b.route.isBlank()) ? b.route : sec.route;
                        hits.add(new SearchHit(ch.number, ch.title, sec.heading, shorten(b.text, 96), route));
                        break;
                    }
                }
            }
            if (hits.size() >= 40) break;
        }
        return hits;
    }

    private static String shorten(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, Math.max(0, max - 3)) + "...";
    }

    private static GuideModels.GuideBundle loadBundle(String locale) {
        if (CACHE.containsKey(locale)) {
            return CACHE.get(locale);
        }
        String path = "/assets/controlcraft/guide/guide_" + locale + ".json";
        try (InputStream in = GuideRepository.class.getResourceAsStream(path)) {
            if (in == null) {
                CACHE.put(locale, null);
                return null;
            }
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                GuideModels.GuideBundle bundle = GSON.fromJson(reader, GuideModels.GuideBundle.class);
                CACHE.put(locale, bundle);
                return bundle;
            }
        } catch (Throwable t) {
            ControlCraftClient.LOGGER.warn("Failed to load guide bundle {}: {}", path, t.getMessage());
            CACHE.put(locale, null);
            return null;
        }
    }
}

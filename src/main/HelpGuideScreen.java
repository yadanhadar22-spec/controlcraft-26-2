package dev.controlcraft.guide;

import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Dedicated in-game documentation reader for ControlCraft's 12-chapter,
 * 10,000+ word Help & Guide Center.
 */
public class HelpGuideScreen extends Screen {
    private record ClickRegion(int x, int y, int w, int h, Runnable action) {}

    private record RenderLine(String kind, String text, String route, int stepNumber) {}

    private final Screen parent;
    private int activeChapterNumber;
    private int scrollY = 0;
    private int contentTotalHeight = 0;
    private int tocScroll = 0;
    private String searchQuery = "";

    private EditBox searchBox;
    private Button langButton;
    private final List<ClickRegion> clickRegions = new ArrayList<>();
    private final List<RenderLine> cachedLines = new ArrayList<>();
    private int cachedForWidth = -1;
    private int cachedForChapter = -1;
    private String cachedForLocale = "";
    private String cachedForQuery = "";

    // Layout metrics
    private int panelX, panelY, panelW, panelH;
    private int tocX, tocY, tocW, tocH;
    private int bodyX, bodyY, bodyW, bodyH;

    public HelpGuideScreen(Screen parent, int initialChapterNumber) {
        super(Component.literal("ControlCraft Help & Guide Center"));
        this.parent = parent;
        this.activeChapterNumber = Math.max(1, Math.min(12, initialChapterNumber));
    }

    @Override
    protected void init() {
        this.clearWidgets();
        panelW = Math.min(this.width - 24, 920);
        panelH = Math.min(this.height - 24, 540);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        tocW = Math.max(170, Math.min(220, panelW / 4));
        tocX = panelX + 10;
        tocY = panelY + 46;
        tocH = panelH - 84;

        bodyX = tocX + tocW + 10;
        bodyY = tocY;
        bodyW = panelX + panelW - 10 - bodyX;
        bodyH = tocH;

        int searchW = Math.max(120, Math.min(220, panelW / 4));
        searchBox = new EditBox(this.font, panelX + panelW - 10 - 66 - 6 - 142 - 6 - searchW, panelY + 11, searchW, 20, Component.literal("Search guide"));
        searchBox.setMaxLength(64);
        searchBox.setHint(Component.literal("Search manual..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(q -> {
            this.searchQuery = q;
            this.scrollY = 0;
            invalidateCache();
        });
        this.addRenderableWidget(searchBox);

        String langLabel = "Lang: " + shortLangLabel(GuideLocalization.getConfiguredChoice());
        langButton = Button.builder(Component.literal(langLabel), btn -> {
            String next = GuideLocalization.cycleChoice();
            btn.setMessage(Component.literal("Lang: " + shortLangLabel(next)));
            this.scrollY = 0;
            invalidateCache();
        }).bounds(panelX + panelW - 10 - 66 - 6 - 142, panelY + 11, 142, 20).build();
        this.addRenderableWidget(langButton);

        this.addRenderableWidget(Button.builder(Component.literal("Back"), btn -> this.onClose())
                .bounds(panelX + panelW - 10 - 66, panelY + 11, 66, 20).build());

        // Bottom Prev / Next chapter navigation
        int footY = panelY + panelH - 28;
        this.addRenderableWidget(Button.builder(Component.literal("< Prev Chapter"), btn -> {
            if (activeChapterNumber > 1) {
                activeChapterNumber--;
                searchQuery = "";
                if (searchBox != null) searchBox.setValue("");
                scrollY = 0;
                invalidateCache();
            }
        }).bounds(bodyX, footY, 118, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Next Chapter >"), btn -> {
            GuideModels.GuideBundle bundle = GuideRepository.getEffectiveBundle();
            if (activeChapterNumber < bundle.chapters.size()) {
                activeChapterNumber++;
                searchQuery = "";
                if (searchBox != null) searchBox.setValue("");
                scrollY = 0;
                invalidateCache();
            }
        }).bounds(bodyX + bodyW - 118, footY, 118, 20).build());

        invalidateCache();
    }

    private String shortLangLabel(String code) {
        return switch (code.toLowerCase()) {
            case "en_us" -> "English";
            case "he_il" -> "Hebrew";
            case "ru_ru" -> "Russian";
            default -> "Auto (" + GuideLocalization.resolveEffectiveLocale() + ")";
        };
    }

    private void invalidateCache() {
        cachedForWidth = -1;
    }

    private void ensureContentBuilt(GuideModels.GuideBundle bundle, GuideModels.GuideChapter chapter) {
        String loc = bundle.locale == null ? "en_us" : bundle.locale;
        if (cachedForWidth == bodyW && cachedForChapter == activeChapterNumber
                && cachedForLocale.equals(loc) && cachedForQuery.equals(searchQuery)) {
            return;
        }
        cachedLines.clear();
        cachedForWidth = bodyW;
        cachedForChapter = activeChapterNumber;
        cachedForLocale = loc;
        cachedForQuery = searchQuery;

        int wrapW = Math.max(160, bodyW - 32);

        if (!searchQuery.isBlank()) {
            List<GuideRepository.SearchHit> hits = GuideRepository.search(searchQuery);
            cachedLines.add(new RenderLine("H1", "Search Results: \"" + searchQuery + "\" (" + hits.size() + ")", "", 0));
            if (hits.isEmpty()) {
                cachedLines.add(new RenderLine("NOTE", "No matching passages found. Try broader terms such as color wheel, keybinds, kit, backup, or hotbar.", "", 0));
            } else {
                for (GuideRepository.SearchHit h : hits) {
                    cachedLines.add(new RenderLine("SEARCH_HIT",
                            "Ch " + h.chapterNumber() + " - " + h.chapterTitle() + "  |  " + h.sectionHeading(),
                            "chapter:" + h.chapterNumber(), 0));
                    for (FormattedCharSequence line : this.font.split(Component.literal(h.snippet()), wrapW - 12)) {
                        // Extract plain text is not trivial from FormattedCharSequence; store raw snippet wrapped manually below
                        break;
                    }
                    for (String wl : wrapPlain(h.snippet(), wrapW - 12)) {
                        cachedLines.add(new RenderLine("P", wl, "", 0));
                    }
                    if (h.route() != null && !h.route().isBlank()) {
                        cachedLines.add(new RenderLine("LINK", "Open Setting -> " + routeDisplayName(h.route()), h.route(), 0));
                    }
                    cachedLines.add(new RenderLine("GAP", "", "", 0));
                }
            }
            contentTotalHeight = measureLinesHeight();
            return;
        }

        if (chapter == null) {
            cachedLines.add(new RenderLine("WARN", "Documentation chapter could not be loaded.", "", 0));
            contentTotalHeight = measureLinesHeight();
            return;
        }

        if (!"en_us".equals(loc) && !chapter.translated) {
            cachedLines.add(new RenderLine("WARN",
                    "Translation for Chapter " + chapter.number + " in " + bundle.displayName
                            + " is not complete yet. Showing verified Master English content below so nothing is inaccurate.",
                    "", 0));
        }

        cachedLines.add(new RenderLine("H1", "Chapter " + chapter.number + ": " + chapter.title, "", 0));
        for (String wl : wrapPlain(chapter.summary, wrapW)) {
            cachedLines.add(new RenderLine("SUB", wl, "", 0));
        }
        if (chapter.primaryRoute != null && !chapter.primaryRoute.isBlank()) {
            cachedLines.add(new RenderLine("LINK", "Jump directly to: " + routeDisplayName(chapter.primaryRoute), chapter.primaryRoute, 0));
        }
        cachedLines.add(new RenderLine("GAP", "", "", 0));

        for (GuideModels.GuideSection sec : chapter.sections) {
            cachedLines.add(new RenderLine("H2", sec.heading, sec.route, 0));
            if (sec.route != null && !sec.route.isBlank()) {
                cachedLines.add(new RenderLine("LINK", "Open -> " + routeDisplayName(sec.route), sec.route, 0));
            }
            for (GuideModels.GuideBlock b : sec.blocks) {
                if (b == null || b.text == null) continue;
                switch (b.type) {
                    case "H3" -> cachedLines.add(new RenderLine("H3", b.text, "", 0));
                    case "STEP" -> {
                        List<String> wrapped = wrapPlain(b.text, wrapW - 22);
                        for (int i = 0; i < wrapped.size(); i++) {
                            cachedLines.add(new RenderLine("STEP", wrapped.get(i), "", i == 0 ? b.stepNumber : 0));
                        }
                    }
                    case "TIP", "WARN", "NOTE" -> {
                        for (String wl : wrapPlain(b.text, wrapW - 20)) {
                            cachedLines.add(new RenderLine(b.type, wl, "", 0));
                        }
                        cachedLines.add(new RenderLine("SMALL_GAP", "", "", 0));
                    }
                    case "CODE", "DIAGRAM" -> {
                        for (String rawLine : b.text.split("\n")) {
                            for (String wl : wrapPlain(rawLine, wrapW - 18)) {
                                cachedLines.add(new RenderLine(b.type, wl, "", 0));
                            }
                        }
                        cachedLines.add(new RenderLine("SMALL_GAP", "", "", 0));
                    }
                    case "LINK" -> cachedLines.add(new RenderLine("LINK", b.text, b.route, 0));
                    default -> {
                        for (String wl : wrapPlain(b.text, wrapW)) {
                            cachedLines.add(new RenderLine("P", wl, "", 0));
                        }
                        cachedLines.add(new RenderLine("SMALL_GAP", "", "", 0));
                    }
                }
            }
            cachedLines.add(new RenderLine("GAP", "", "", 0));
        }

        contentTotalHeight = measureLinesHeight();
    }

    private int measureLinesHeight() {
        int h = 16;
        for (RenderLine rl : cachedLines) {
            h += lineHeightFor(rl.kind());
        }
        return h;
    }

    private int lineHeightFor(String kind) {
        return switch (kind) {
            case "H1" -> 22;
            case "H2" -> 18;
            case "H3" -> 15;
            case "LINK" -> 22;
            case "SEARCH_HIT" -> 17;
            case "GAP" -> 10;
            case "SMALL_GAP" -> 5;
            default -> 12;
        };
    }

    private String routeDisplayName(String routeId) {
        return GuideRoute.resolve(routeId).map(GuideRoute.Target::displayPath).orElse(routeId);
    }

    private List<String> wrapPlain(String text, int maxWidth) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            out.add("");
            return out;
        }
        String[] words = text.split("\\s+");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            String candidate = cur.isEmpty() ? w : cur + " " + w;
            if (this.font.width(candidate) <= maxWidth || cur.isEmpty()) {
                cur.setLength(0);
                cur.append(candidate);
            } else {
                out.add(cur.toString());
                cur.setLength(0);
                cur.append(w);
            }
        }
        if (!cur.isEmpty()) out.add(cur.toString());
        return out;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        clickRegions.clear();
        int accent = ControlTheme.getAccent();

        g.fill(0, 0, this.width, this.height, 0xCC06090F);
        UiRenderer.drawRoundedPanel(g, panelX, panelY, panelW, panelH, ControlTheme.bgPanel(), ControlTheme.borderFocus());

        // Header
        g.text(this.font, Component.literal("Help & Guide Center"), panelX + 14, panelY + 11, ControlTheme.TEXT_PRIMARY, false);
        int totalWords = GuideRepository.getMasterWordCount();
        g.text(this.font, Component.literal("12 Chapters  |  " + totalWords + " words  |  Deep-Linked Manual"),
                panelX + 14, panelY + 24, ControlTheme.TEXT_MUTED, false);
        g.fill(panelX + 10, panelY + 38, panelX + panelW - 10, panelY + 39, ControlTheme.BORDER_SUBTLE);

        GuideModels.GuideBundle bundle = GuideRepository.getEffectiveBundle();
        GuideModels.GuideChapter activeChapter = null;
        for (GuideModels.GuideChapter c : bundle.chapters) {
            if (c.number == activeChapterNumber) {
                activeChapter = c;
                break;
            }
        }
        if (activeChapter == null && !bundle.chapters.isEmpty()) {
            activeChapter = bundle.chapters.get(0);
            activeChapterNumber = activeChapter.number;
        }

        // Left TOC sidebar
        UiRenderer.drawRoundedPanel(g, tocX, tocY, tocW, tocH, ControlTheme.bgSidebar(), ControlTheme.BORDER_SUBTLE);
        g.text(this.font, Component.literal("TABLE OF CONTENTS"), tocX + 8, tocY + 7, ControlTheme.TEXT_MUTED, false);
        int ty = tocY + 22 - tocScroll;
        int itemH = 26;
        g.enableScissor(tocX + 2, tocY + 18, tocX + tocW - 2, tocY + tocH - 2);
        for (GuideModels.GuideChapter ch : bundle.chapters) {
            if (ty + itemH >= tocY + 18 && ty <= tocY + tocH) {
                boolean selected = searchQuery.isBlank() && ch.number == activeChapterNumber;
                boolean hovered = UiRenderer.isInside(mouseX, mouseY, tocX + 4, ty, tocW - 8, itemH - 2);
                int bg = selected ? ControlTheme.withAlpha(accent, 0.20f) : (hovered ? ControlTheme.bgCardHover() : 0x00000000);
                int border = selected ? accent : 0x00000000;
                if (bg != 0) {
                    UiRenderer.drawPanel(g, tocX + 4, ty, tocW - 8, itemH - 2, bg, border);
                }
                int dotColor = ch.translated ? ControlTheme.SUCCESS : ControlTheme.WARNING;
                g.fill(tocX + 8, ty + 9, tocX + 12, ty + 13, dotColor);
                String lbl = this.font.plainSubstrByWidth(ch.number + ". " + ch.title, tocW - 26);
                g.text(this.font, Component.literal(lbl), tocX + 16, ty + 7,
                        selected ? ControlTheme.TEXT_PRIMARY : ControlTheme.TEXT_SECONDARY, false);
                final int targetNum = ch.number;
                if (ty >= tocY + 18 && ty + itemH <= tocY + tocH + 6) {
                    clickRegions.add(new ClickRegion(tocX + 4, ty, tocW - 8, itemH - 2, () -> {
                        activeChapterNumber = targetNum;
                        searchQuery = "";
                        if (searchBox != null) searchBox.setValue("");
                        scrollY = 0;
                        invalidateCache();
                    }));
                }
            }
            ty += itemH;
        }
        g.disableScissor();

        // Reading pane
        ensureContentBuilt(bundle, activeChapter);
        UiRenderer.drawRoundedPanel(g, bodyX, bodyY, bodyW, bodyH, ControlTheme.bgMain(), ControlTheme.BORDER_SUBTLE);

        int maxScroll = Math.max(0, contentTotalHeight - bodyH + 10);
        if (scrollY > maxScroll) scrollY = maxScroll;
        if (scrollY < 0) scrollY = 0;

        int ry = bodyY + 10 - scrollY;
        g.enableScissor(bodyX + 2, bodyY + 2, bodyX + bodyW - 10, bodyY + bodyH - 2);
        for (RenderLine rl : cachedLines) {
            int lh = lineHeightFor(rl.kind());
            if (ry + lh >= bodyY && ry <= bodyY + bodyH) {
                int rx = bodyX + 12;
                switch (rl.kind()) {
                    case "H1" -> {
                        g.text(this.font, Component.literal(this.font.plainSubstrByWidth(rl.text(), bodyW - 28)), rx, ry + 4, accent, false);
                        g.fill(rx, ry + 17, bodyX + bodyW - 18, ry + 18, ControlTheme.BORDER_SUBTLE);
                    }
                    case "H2" -> {
                        g.fill(rx, ry + 3, rx + 3, ry + 13, accent);
                        g.text(this.font, Component.literal(this.font.plainSubstrByWidth(rl.text(), bodyW - 34)), rx + 8, ry + 4, ControlTheme.TEXT_PRIMARY, false);
                    }
                    case "H3" -> g.text(this.font, Component.literal(rl.text()), rx, ry + 3, ControlTheme.ACCENT_ICE_BLUE, false);
                    case "SUB" -> g.text(this.font, Component.literal(rl.text()), rx, ry + 1, ControlTheme.TEXT_SECONDARY, false);
                    case "STEP" -> {
                        if (rl.stepNumber() > 0) {
                            g.text(this.font, Component.literal(rl.stepNumber() + "."), rx, ry + 1, accent, false);
                        }
                        g.text(this.font, Component.literal(rl.text()), rx + 18, ry + 1, ControlTheme.TEXT_PRIMARY, false);
                    }
                    case "TIP" -> {
                        g.fill(rx, ry, bodyX + bodyW - 18, ry + lh, 0x2210B981);
                        g.fill(rx, ry, rx + 3, ry + lh, ControlTheme.SUCCESS);
                        g.text(this.font, Component.literal(rl.text()), rx + 8, ry + 2, 0xFFD1FAE5, false);
                    }
                    case "WARN" -> {
                        g.fill(rx, ry, bodyX + bodyW - 18, ry + lh, 0x22F59E0B);
                        g.fill(rx, ry, rx + 3, ry + lh, ControlTheme.WARNING);
                        g.text(this.font, Component.literal(rl.text()), rx + 8, ry + 2, 0xFFFEF3C7, false);
                    }
                    case "NOTE" -> {
                        g.fill(rx, ry, bodyX + bodyW - 18, ry + lh, 0x2238BDF8);
                        g.fill(rx, ry, rx + 3, ry + lh, ControlTheme.ACCENT_ICE_BLUE);
                        g.text(this.font, Component.literal(rl.text()), rx + 8, ry + 2, 0xFFE0F2FE, false);
                    }
                    case "CODE", "DIAGRAM" -> {
                        g.fill(rx, ry, bodyX + bodyW - 18, ry + lh, 0xFF0A0F18);
                        g.text(this.font, Component.literal(rl.text()), rx + 6, ry + 2, 0xFF93C5FD, false);
                    }
                    case "LINK" -> {
                        int bw = Math.min(bodyW - 30, Math.max(120, this.font.width(rl.text()) + 20));
                        boolean hov = UiRenderer.isInside(mouseX, mouseY, rx, ry + 2, bw, 17);
                        UiRenderer.drawPanel(g, rx, ry + 2, bw, 17,
                                hov ? ControlTheme.withAlpha(accent, 0.28f) : ControlTheme.withAlpha(accent, 0.14f),
                                accent);
                        g.text(this.font, Component.literal(this.font.plainSubstrByWidth(rl.text(), bw - 12)), rx + 8, ry + 6, ControlTheme.TEXT_PRIMARY, false);
                        final String rId = rl.route();
                        if (ry >= bodyY && ry + 19 <= bodyY + bodyH) {
                            clickRegions.add(new ClickRegion(rx, ry + 2, bw, 17, () -> GuideNavigationRouter.openRoute(this, rId)));
                        }
                    }
                    case "SEARCH_HIT" -> {
                        boolean hov = UiRenderer.isInside(mouseX, mouseY, rx, ry, bodyW - 28, 14);
                        g.text(this.font, Component.literal(this.font.plainSubstrByWidth(rl.text(), bodyW - 28)),
                                rx, ry + 2, hov ? ControlTheme.TEXT_PRIMARY : accent, false);
                        final String rId = rl.route();
                        if (rId != null && rId.startsWith("chapter:")) {
                            int num = Integer.parseInt(rId.substring("chapter:".length()));
                            clickRegions.add(new ClickRegion(rx, ry, bodyW - 28, 14, () -> {
                                activeChapterNumber = num;
                                searchQuery = "";
                                if (searchBox != null) searchBox.setValue("");
                                scrollY = 0;
                                invalidateCache();
                            }));
                        }
                    }
                    case "P" -> g.text(this.font, Component.literal(rl.text()), rx, ry + 1, ControlTheme.TEXT_PRIMARY, false);
                    default -> {}
                }
            }
            ry += lh;
        }
        g.disableScissor();

        UiRenderer.drawScrollbar(g, bodyX + bodyW - 8, bodyY + 6, bodyH - 12, scrollY, bodyH, Math.max(bodyH, contentTotalHeight), accent);

        // Footer center status
        int footY = panelY + panelH - 22;
        String chWords = activeChapter != null ? activeChapter.countWords() + " words" : "";
        String status = "Chapter " + activeChapterNumber + " / " + bundle.chapters.size() + "   •   " + chWords;
        g.text(this.font, Component.literal(status),
                bodyX + (bodyW - this.font.width(status)) / 2, footY, ControlTheme.TEXT_MUTED, false);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        for (ClickRegion r : clickRegions) {
            if (UiRenderer.isInside(event.x(), event.y(), r.x(), r.y(), r.w(), r.h())) {
                r.action().run();
                return true;
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollYDelta) {
        if (UiRenderer.isInside(mouseX, mouseY, tocX, tocY, tocW, tocH)) {
            int maxToc = Math.max(0, 12 * 26 - tocH + 26);
            tocScroll = Math.max(0, Math.min(maxToc, tocScroll - (int) (scrollYDelta * 26)));
            return true;
        }
        int maxScroll = Math.max(0, contentTotalHeight - bodyH + 10);
        scrollY = Math.max(0, Math.min(maxScroll, scrollY - (int) (scrollYDelta * 36)));
        return true;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null && this.minecraft.gui != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }
}

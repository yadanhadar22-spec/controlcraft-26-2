package dev.controlcraft.config;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ActivityLog {
    public record Entry(String timestamp, String category, String description) {}

    private static final int MAX_ENTRIES = 30;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private final List<Entry> entries = new ArrayList<>();

    public synchronized void record(String category, String description) {
        if (description == null || description.isBlank()) return;
        String ts = LocalTime.now().format(TIME_FMT);
        entries.add(0, new Entry(ts, category, description));
        if (entries.size() > MAX_ENTRIES) {
            entries.remove(entries.size() - 1);
        }
    }

    public synchronized List<Entry> getEntries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public synchronized void clear() {
        entries.clear();
    }
}

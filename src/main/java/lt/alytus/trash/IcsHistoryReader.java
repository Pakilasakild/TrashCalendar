package lt.alytus.trash;

import lt.alytus.trash.SmartScheduleParser.CollectionEvent;
import lt.alytus.trash.SmartScheduleParser.TrashType;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class IcsHistoryReader {

    public record LoadedHistory(
            String sourceName,
            Set<String> existingKeys,
            int totalEventsScanned,
            int trashEventsFound
    ) {
        public static LoadedHistory empty() {
            return new LoadedHistory("", Set.of(), 0, 0);
        }

        public boolean isEmpty() {
            return sourceName.isEmpty();
        }
    }

    public record SplitResult(List<CollectionEvent> newEvents, List<CollectionEvent> skippedEvents) {}

    private static final Pattern DATE_PREFIX = Pattern.compile("^(\\d{8})");
    private static final Pattern TRASH_CODE_HINT = Pattern.compile(".*\\b(mka|stkl)\\b.*");
    private static final Pattern PAREN_CODE_HINT = Pattern.compile(".*\\((?:[^)]*,\\s*)?(mka|ma|pa|stkl)\\).*");
    private static final Pattern STANDALONE_TRASH = Pattern.compile("^(misri\\w*|maist\\w*|plastik\\w*|pakuo\\w*|stikl\\w*)$");

    private static final Pattern WORD_MKA = Pattern.compile("\\bmka\\b");
    private static final Pattern WORD_MA = Pattern.compile("\\bma\\b");
    private static final Pattern WORD_PA = Pattern.compile("\\bpa\\b");
    private static final Pattern WORD_STKL = Pattern.compile("\\bstkl\\b");

    public static String keyOf(LocalDate date, TrashType type) {
        return date.toString() + ":" + type.code;
    }

    public static String keyOf(CollectionEvent event) {
        return keyOf(event.date(), event.type());
    }

    /**
     * Reads existing trash events from either a single .ics file or a Google Calendar export .zip file.
     */
    public static LoadedHistory load(File file) throws IOException {
        if (file == null || !file.isFile()) {
            return LoadedHistory.empty();
        }

        Set<String> keys = new HashSet<>();
        int[] counts = new int[2]; // counts[0] = total VEVENTs, counts[1] = matched trash VEVENTs
        String lowerName = file.getName().toLowerCase(Locale.ROOT);

        if (lowerName.endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(file, StandardCharsets.UTF_8)) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (!entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".ics")) {
                        try (InputStream is = zip.getInputStream(entry)) {
                            String content = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                            parseIcsContent(content, keys, counts);
                        }
                    }
                }
            }
        } else {
            String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            parseIcsContent(content, keys, counts);
        }

        return new LoadedHistory(file.getName(), Collections.unmodifiableSet(keys), counts[0], counts[1]);
    }

    public static SplitResult split(List<CollectionEvent> events, LoadedHistory history) {
        if (history == null || history.existingKeys().isEmpty()) {
            return new SplitResult(new ArrayList<>(events), List.of());
        }

        List<CollectionEvent> fresh = new ArrayList<>();
        List<CollectionEvent> skipped = new ArrayList<>();
        for (CollectionEvent event : events) {
            if (history.existingKeys().contains(keyOf(event))) {
                skipped.add(event);
            } else {
                fresh.add(event);
            }
        }
        return new SplitResult(fresh, skipped);
    }

    private static void parseIcsContent(String rawContent, Set<String> outKeys, int[] counts) {
        // RFC 5545 line unfolding (lines starting with space or tab continue the previous line)
        String unfolded = rawContent.replaceAll("\\r?\\n[ \\t]", "");
        String[] lines = unfolded.split("\\r?\\n");

        boolean inEvent = false;
        boolean inAlarm = false;
        boolean cancelled = false;
        LocalDate date = null;
        String summary = "";
        String uid = "";
        String categories = "";

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.equalsIgnoreCase("BEGIN:VEVENT")) {
                inEvent = true;
                inAlarm = false;
                cancelled = false;
                date = null;
                summary = "";
                uid = "";
                categories = "";
                continue;
            }
            if (trimmed.equalsIgnoreCase("END:VEVENT")) {
                if (inEvent && !cancelled && date != null) {
                    counts[0]++;
                    TrashType type = detectTrashType(uid, summary, categories);
                    if (type != null) {
                        outKeys.add(keyOf(date, type));
                        counts[1]++;
                    }
                }
                inEvent = false;
                inAlarm = false;
                continue;
            }
            if (!inEvent) continue;

            if (trimmed.equalsIgnoreCase("BEGIN:VALARM")) {
                inAlarm = true;
                continue;
            }
            if (trimmed.equalsIgnoreCase("END:VALARM")) {
                inAlarm = false;
                continue;
            }
            if (inAlarm) continue;

            int colon = line.indexOf(':');
            if (colon <= 0) continue;

            String propHeader = line.substring(0, colon).toUpperCase(Locale.ROOT);
            int semi = propHeader.indexOf(';');
            String propName = (semi >= 0) ? propHeader.substring(0, semi) : propHeader;
            String value = line.substring(colon + 1).trim();

            switch (propName) {
                case "DTSTART" -> date = parseIcsDate(value);
                case "SUMMARY" -> summary = unescapeIcs(value);
                case "UID" -> uid = value;
                case "CATEGORIES" -> categories = unescapeIcs(value);
                case "STATUS" -> cancelled = value.equalsIgnoreCase("CANCELLED");
                default -> {}
            }
        }
    }

    private static LocalDate parseIcsDate(String value) {
        Matcher m = DATE_PREFIX.matcher(value);
        if (!m.find()) return null;
        try {
            return LocalDate.parse(m.group(1), DateTimeFormatter.BASIC_ISO_DATE);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static TrashType detectTrashType(String uid, String summary, String categories) {
        String normUid = SmartScheduleParser.normalize(uid);
        String normSum = SmartScheduleParser.normalize(summary).trim();

        // Never treat our own "update schedule" reminders as trash pickup dates
        if (normUid.contains("-update@") || normSum.contains("atnaujinti grafik")) {
            return null;
        }

        if (normUid.contains("alytus-trash")) {
            if (normUid.contains("-mka@") || normUid.contains("-mis-")) return TrashType.MKA;
            if (normUid.contains("-ma@") || normUid.contains("-mai-")) return TrashType.MA;
            if (normUid.contains("-pa@")) return TrashType.PLASTIKAS;
            if (normUid.contains("-stkl@")) return TrashType.STIKLAS;
        }

        String normCat = SmartScheduleParser.normalize(categories).trim();

        // Ignore unrelated personal events if the user feeds a full Google Calendar export
        boolean looksLikeTrash = normCat.contains("siuksl")
                || normSum.contains("siuksl")
                || normSum.contains("atliek")
                || TRASH_CODE_HINT.matcher(normSum).matches()
                || PAREN_CODE_HINT.matcher(normSum).matches()
                || STANDALONE_TRASH.matcher(normSum).matches();

        if (!looksLikeTrash) return null;

        if (WORD_MKA.matcher(normSum).find()) return TrashType.MKA;
        if (WORD_STKL.matcher(normSum).find()) return TrashType.STIKLAS;
        if (WORD_PA.matcher(normSum).find()) return TrashType.PLASTIKAS;
        if (WORD_MA.matcher(normSum).find()) return TrashType.MA;

        if (normSum.contains("misri")) return TrashType.MKA;
        if (normSum.contains("maist")) return TrashType.MA;
        if (normSum.contains("plastik") || normSum.contains("pakuo") || normSum.contains("popier")) {
            return TrashType.PLASTIKAS;
        }
        if (normSum.contains("stikl")) return TrashType.STIKLAS;

        return null;
    }

    private static String unescapeIcs(String text) {
        return text.replace("\\n", "\n")
                .replace("\\N", "\n")
                .replace("\\,", ",")
                .replace("\\;", ";")
                .replace("\\\\", "\\");
    }
}

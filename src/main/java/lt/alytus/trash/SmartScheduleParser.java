package lt.alytus.trash;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import technology.tabula.ObjectExtractor;
import technology.tabula.Page;
import technology.tabula.RectangularTextContainer;
import technology.tabula.Table;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SmartScheduleParser {

    public enum TrashType {
        MKA(1, "mka", "Mišrios komunalinės atliekos (MKA)",
                "misri\\w*\\s+komunalin\\w*",
                "\\b(mka|misri\\w*)\\b"),
        MA(2, "ma", "Maisto atliekos (MA)",
                "maist\\w*\\s+atliek\\w*",
                "\\b(ma|maist\\w*)\\b"),
        PLASTIKAS(3, "pa", "Plastikas ir pakuotės (PA)",
                "(plastik\\w*|popier\\w*|pakuo\\w*|antrini\\w*)",
                "\\b(pa|plastik\\w*|popier\\w*|pakuo\\w*)\\b"),
        STIKLAS(4, "stkl", "Stiklo atliekos (STKL)",
                "stikl\\w*",
                "\\b(stkl|stikl\\w*)\\b");

        public final int id;
        public final String code;
        public final String label;
        final Pattern titleRegex;
        final Pattern rowRegex;

        TrashType(int id, String code, String label, String titleStem, String rowPattern) {
            this.id = id;
            this.code = code;
            this.label = label;
            this.titleRegex = Pattern.compile(titleStem + "[^.]{0,120}grafik\\w*", Pattern.DOTALL);
            this.rowRegex = Pattern.compile(rowPattern);
        }
    }

    public record ScheduleRow(
            TrashType type,
            String sourceFile,
            int pageNumber,
            String regionText,
            Map<YearMonth, List<Integer>> daysByMonth
    ) {
        public int totalDates() {
            return daysByMonth.values().stream().mapToInt(List::size).sum();
        }

        public List<CollectionEvent> toEvents() {
            List<CollectionEvent> list = new ArrayList<>();
            for (Map.Entry<YearMonth, List<Integer>> e : daysByMonth.entrySet()) {
                for (int day : e.getValue()) {
                    list.add(new CollectionEvent(e.getKey().atDay(day), type, regionText));
                }
            }
            return list;
        }

        @Override
        public String toString() {
            String clean = regionText.length() > 95
                    ? regionText.substring(0, 95) + "..."
                    : regionText;
            return String.format("[p.%d | %d dates] %s", pageNumber, totalDates(), clean);
        }
    }

    public record CollectionEvent(LocalDate date, TrashType type, String matchedRegion) {}

    private record MonthRule(Pattern pattern, int month) {}

    private static final List<MonthRule> MONTH_RULES = List.of(
            new MonthRule(Pattern.compile(".*\\bsaus\\w*.*"), 1),
            new MonthRule(Pattern.compile(".*\\b(vasar\\w*|vas\\.?)\\b.*"), 2),
            new MonthRule(Pattern.compile(".*\\bkov\\w*.*"), 3),
            new MonthRule(Pattern.compile(".*\\b(baland\\w*|bal\\.?)\\b.*"), 4),
            new MonthRule(Pattern.compile(".*\\b(geguz\\w*|geg\\.?)\\b.*"), 5),
            new MonthRule(Pattern.compile(".*\\b(birzel\\w*|birz\\.?)\\b.*"), 6),
            new MonthRule(Pattern.compile(".*\\bliep\\w*.*"), 7),
            new MonthRule(Pattern.compile(".*\\brugp\\w*.*"), 8),
            new MonthRule(Pattern.compile(".*\\brugs\\w*.*"), 9),
            new MonthRule(Pattern.compile(".*\\bspal\\w*.*"), 10),
            new MonthRule(Pattern.compile(".*\\blapk\\w*.*"), 11),
            new MonthRule(Pattern.compile(".*\\bgruod\\w*.*"), 12)
    );

    private static final Pattern ROMAN_WEEKDAY = Pattern.compile("^(i|ii|iii|iv|v|vi|vii)$");
    private static final Pattern DAY_PATTERN = Pattern.compile("\\b(\\d{1,2})\\b");
    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(20\\d{2})\\b");

    public static List<ScheduleRow> parseAll(List<File> pdfFiles) throws IOException {
        List<ScheduleRow> results = new ArrayList<>();
        for (File pdf : pdfFiles) {
            if (pdf != null && pdf.isFile()) {
                results.addAll(parsePdf(pdf));
            }
        }
        return results;
    }

    public static List<ScheduleRow> parsePdf(File pdfFile) throws IOException {
        List<ScheduleRow> results = new ArrayList<>();
        TrashType filenameHint = detectUniqueType(normalize(pdfFile.getName()), false);

        try (PDDocument doc = PDDocument.load(pdfFile);
             ObjectExtractor extractor = new ObjectExtractor(doc)) {

            SpreadsheetExtractionAlgorithm sea = new SpreadsheetExtractionAlgorithm();
            int docStartYear = detectStartYear(extractPageText(doc, 1), 2026);
            TrashType carriedPageType = null;

            for (int pageNum = 1; pageNum <= doc.getNumberOfPages(); pageNum++) {
                String pageTextNorm = normalize(extractPageText(doc, pageNum));
                int pageStartYear = detectStartYear(pageTextNorm, docStartYear);

                Set<TrashType> pageTitleTypes = detectTypesInText(pageTextNorm, true);
                TrashType pageType = (pageTitleTypes.size() == 1)
                        ? pageTitleTypes.iterator().next()
                        : null;

                if (pageType != null) {
                    carriedPageType = pageType;
                }

                Page page = extractor.extract(pageNum);
                for (Table table : sea.extract(page)) {
                    parseTable(
                            table,
                            pdfFile.getName(),
                            pageNum,
                            pageStartYear,
                            pageType,
                            pageTitleTypes,
                            carriedPageType,
                            filenameHint,
                            results
                    );
                }
            }
        }
        return results;
    }

    private static void parseTable(
            Table table,
            String fileName,
            int pageNum,
            int startYear,
            TrashType pageType,
            Set<TrashType> pageTitleTypes,
            TrashType carriedPageType,
            TrashType filenameHint,
            List<ScheduleRow> out
    ) {
        Map<Integer, YearMonth> monthColumns = Collections.emptyMap();
        int firstMonthCol = -1;
        StringBuilder tableBanner = new StringBuilder();
        TrashType tableType = null;

        String lastRegion = "";
        TrashType lastTypeForRegion = null;
        Set<TrashType> typesSeenForLastRegion = EnumSet.noneOf(TrashType.class);
        List<ScheduleRow> pendingRegionRows = new ArrayList<>();

        for (List<RectangularTextContainer> rawRow : table.getRows()) {
            List<String> cells = extractRowStrings(rawRow);

            Map<Integer, YearMonth> detectedMonths = detectMonthColumns(cells, startYear);
            if (!detectedMonths.isEmpty()) {
                monthColumns = detectedMonths;
                firstMonthCol = Collections.min(monthColumns.keySet());
                tableType = detectUniqueType(normalize(tableBanner.toString()), true);
                continue;
            }

            if (monthColumns.isEmpty()) {
                tableBanner.append(' ').append(String.join(" ", cells));
                continue;
            }

            // Inspect ALL columns to the left of the first month column:
            // separate waste-type label cells (e.g. "Plastikas", "Stiklas") from real region cells.
            TrashType rowLabelType = null;
            List<String> regionParts = new ArrayList<>();

            for (int c = 0; c < firstMonthCol && c < cells.size(); c++) {
                String cell = cells.get(c);
                if (cell.isEmpty()) continue;

                String cellNorm = normalize(cell);
                if (ROMAN_WEEKDAY.matcher(cellNorm).matches()) continue;

                // Short label cells like "Plastikas", "Pakuotė", "Stiklas", "Popierius/Plastikas"
                if (cellNorm.length() <= 40) {
                    TrashType detected = detectUniqueType(cellNorm, false);
                    if (detected != null) {
                        rowLabelType = detected;
                        continue;
                    }
                }
                regionParts.add(cell);
            }

            String rawRegion = String.join(" ", regionParts).trim();
            Map<YearMonth, List<Integer>> days = extractDays(cells, monthColumns);
            if (days.isEmpty()) {
                // Row had region text only (no dates yet) — remember it for the following row
                if (!rawRegion.isEmpty()) {
                    lastRegion = rawRegion;
                    typesSeenForLastRegion.clear();
                    lastTypeForRegion = null;
                }
                continue;
            }

            TrashType resolvedType = resolveType(
                    rowLabelType, tableType, pageType, pageTitleTypes,
                    carriedPageType, filenameHint, lastTypeForRegion
            );
            if (resolvedType == null) continue;

            if (!rawRegion.isEmpty()) {
                // Backfill any preceding sub-row whose vertically merged region appeared on this row
                if (!pendingRegionRows.isEmpty()) {
                    typesSeenForLastRegion.clear();
                    for (ScheduleRow pending : pendingRegionRows) {
                        out.add(new ScheduleRow(
                                pending.type(), pending.sourceFile(), pending.pageNumber(),
                                rawRegion, pending.daysByMonth()
                        ));
                        typesSeenForLastRegion.add(pending.type());
                    }
                    pendingRegionRows.clear();
                } else {
                    typesSeenForLastRegion.clear();
                }

                lastRegion = rawRegion;
                out.add(new ScheduleRow(resolvedType, fileName, pageNum, rawRegion, days));
                typesSeenForLastRegion.add(resolvedType);
                lastTypeForRegion = resolvedType;
            } else {
                // Vertically merged cell with empty region text on this sub-row
                if (!lastRegion.isEmpty() && !typesSeenForLastRegion.contains(resolvedType)) {
                    out.add(new ScheduleRow(resolvedType, fileName, pageNum, lastRegion, days));
                    typesSeenForLastRegion.add(resolvedType);
                    lastTypeForRegion = resolvedType;
                } else {
                    // Region text is likely on the next sub-row (bottom-aligned merge)
                    pendingRegionRows.add(new ScheduleRow(resolvedType, fileName, pageNum, "", days));
                    lastTypeForRegion = resolvedType;
                }
            }
        }

        // Flush any trailing pending rows if they exist
        if (!pendingRegionRows.isEmpty() && !lastRegion.isEmpty()) {
            for (ScheduleRow pending : pendingRegionRows) {
                out.add(new ScheduleRow(
                        pending.type(), pending.sourceFile(), pending.pageNumber(),
                        lastRegion, pending.daysByMonth()
                ));
            }
        }
    }

    private static TrashType resolveType(
            TrashType rowLabelType,
            TrashType tableType,
            TrashType pageType,
            Set<TrashType> pageTitleTypes,
            TrashType carriedPageType,
            TrashType filenameHint,
            TrashType lastTypeForRegion
    ) {
        if (rowLabelType != null) return rowLabelType;
        if (tableType != null) return tableType;
        if (pageType != null) return pageType;

        if (pageTitleTypes.contains(TrashType.PLASTIKAS) && pageTitleTypes.contains(TrashType.STIKLAS)) {
            return (lastTypeForRegion == TrashType.PLASTIKAS) ? TrashType.STIKLAS : TrashType.PLASTIKAS;
        }
        if (carriedPageType != null) return carriedPageType;
        return filenameHint;
    }

    private static Map<Integer, YearMonth> detectMonthColumns(List<String> cells, int startYear) {
        Map<Integer, Integer> rawCols = new LinkedHashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            String cellNorm = normalize(cells.get(i));
            if (cellNorm.isEmpty() || cellNorm.length() > 25) continue;
            for (MonthRule rule : MONTH_RULES) {
                if (rule.pattern().matcher(cellNorm).matches()) {
                    rawCols.put(i, rule.month());
                    break;
                }
            }
        }
        if (rawCols.size() < 3) return Collections.emptyMap();

        Map<Integer, YearMonth> result = new LinkedHashMap<>();
        int currentYear = startYear;
        int prevMonth = -1;
        for (Map.Entry<Integer, Integer> entry : rawCols.entrySet()) {
            int month = entry.getValue();
            if (prevMonth != -1 && month < prevMonth) {
                currentYear++;
            }
            result.put(entry.getKey(), YearMonth.of(currentYear, month));
            prevMonth = month;
        }
        return result;
    }

    private static Map<YearMonth, List<Integer>> extractDays(
            List<String> cells, Map<Integer, YearMonth> monthColumns) {
        Map<YearMonth, List<Integer>> daysByMonth = new LinkedHashMap<>();
        for (Map.Entry<Integer, YearMonth> entry : monthColumns.entrySet()) {
            int col = entry.getKey();
            if (col >= cells.size()) continue;

            YearMonth ym = entry.getValue();
            Matcher m = DAY_PATTERN.matcher(cells.get(col));
            List<Integer> days = new ArrayList<>();
            while (m.find()) {
                int day = Integer.parseInt(m.group(1));
                if (day >= 1 && day <= ym.lengthOfMonth()) {
                    days.add(day);
                }
            }
            if (!days.isEmpty()) {
                daysByMonth.put(ym, days);
            }
        }
        return daysByMonth;
    }

    private static Set<TrashType> detectTypesInText(String normalizedText, boolean requireGrafikasTitle) {
        Set<TrashType> matched = EnumSet.noneOf(TrashType.class);
        for (TrashType type : TrashType.values()) {
            Pattern p = requireGrafikasTitle ? type.titleRegex : type.rowRegex;
            if (p.matcher(normalizedText).find()) {
                matched.add(type);
            }
        }
        return matched;
    }

    private static TrashType detectUniqueType(String normalizedText, boolean requireGrafikasTitle) {
        Set<TrashType> matched = detectTypesInText(normalizedText, requireGrafikasTitle);
        return (matched.size() == 1) ? matched.iterator().next() : null;
    }

    private static List<String> extractRowStrings(List<RectangularTextContainer> row) {
        List<String> cells = new ArrayList<>(row.size());
        for (RectangularTextContainer cell : row) {
            cells.add(cell.getText().replace("\r", " ").replace("\n", " ").replaceAll("\\s+", " ").trim());
        }
        return cells;
    }

    private static int detectStartYear(String text, int fallback) {
        Matcher m = YEAR_PATTERN.matcher(text);
        return m.find() ? Integer.parseInt(m.group(1)) : fallback;
    }

    private static String extractPageText(PDDocument doc, int pageNum) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(pageNum);
        stripper.setEndPage(pageNum);
        return stripper.getText(doc);
    }

    public static List<ScheduleRow> findMatches(List<ScheduleRow> allRows, TrashType type, String query) {
        String normQuery = normalize(query);
        return allRows.stream()
                .filter(r -> r.type() == type && normalize(r.regionText()).contains(normQuery))
                .toList();
    }

    public static String normalize(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }
}

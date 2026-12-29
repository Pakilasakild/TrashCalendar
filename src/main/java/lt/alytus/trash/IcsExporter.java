package lt.alytus.trash;

import lt.alytus.trash.SmartScheduleParser.CollectionEvent;
import lt.alytus.trash.SmartScheduleParser.TrashType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class IcsExporter {

    public record UpdateReminder(LocalDate reminderDate, LocalDate finalPickupDate, TrashType type) {}

    private static final DateTimeFormatter ICS_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String CYAN_NAME = "cyan";
    private static final String CYAN_HEX = "#00BCD4";

    public static void writeIcs(List<CollectionEvent> events, Path outputPath, String regionLabel)
            throws IOException {
        writeIcs(events, outputPath, regionLabel, -1);
    }

    /**
     * @param updateReminderDaysBefore 0 = on each type's final pickup day, >0 = N days before, <0 = disabled
     */
    public static void writeIcs(
            List<CollectionEvent> events,
            Path outputPath,
            String regionLabel,
            int updateReminderDaysBefore) throws IOException {

        List<CollectionEvent> sorted = events.stream()
                .sorted(Comparator.comparing(CollectionEvent::date).thenComparing(e -> e.type().id))
                .toList();

        List<UpdateReminder> reminders = buildFinalReminders(sorted, updateReminderDaysBefore);

        String dtStamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
                .withZone(ZoneOffset.UTC)
                .format(Instant.now());

        StringBuilder sb = new StringBuilder();
        sb.append("BEGIN:VCALENDAR\r\n");
        sb.append("VERSION:2.0\r\n");
        sb.append("PRODID:-//AlytusTrashCalendar//DesktopApp//LT\r\n");
        sb.append("CALSCALE:GREGORIAN\r\n");
        sb.append("X-WR-CALNAME:").append(escapeIcs("Šiukšlės - " + regionLabel)).append("\r\n");
        sb.append("X-WR-TIMEZONE:Europe/Vilnius\r\n");
        sb.append("COLOR:").append(CYAN_NAME).append("\r\n");
        sb.append("X-APPLE-CALENDAR-COLOR:").append(CYAN_HEX).append("\r\n");

        // Regular trash collection events
        for (CollectionEvent event : sorted) {
            String start = event.date().format(ICS_DATE);
            String end = event.date().plusDays(1).format(ICS_DATE);
            String uid = start + "-" + event.type().code + "@alytus-trash-calendar";
            String title = formatTitle(event.type());

            sb.append("BEGIN:VEVENT\r\n");
            sb.append("UID:").append(uid).append("\r\n");
            sb.append("DTSTAMP:").append(dtStamp).append("\r\n");
            sb.append("DTSTART;VALUE=DATE:").append(start).append("\r\n");
            sb.append("DTEND;VALUE=DATE:").append(end).append("\r\n");
            sb.append("SUMMARY:").append(escapeIcs(title)).append("\r\n");
            sb.append("COLOR:").append(CYAN_NAME).append("\r\n");
            sb.append("CATEGORIES:Šiukšlės\r\n");
            sb.append("DESCRIPTION:").append(escapeIcs(
                    "Išstumti konteinerį iš vakaro (tuštinimas 07:00–22:00). Maršrutas: " + event.matchedRegion()
            )).append("\r\n");

            sb.append("BEGIN:VALARM\r\n");
            sb.append("ACTION:DISPLAY\r\n");
            sb.append("DESCRIPTION:Rytoj: ").append(escapeIcs(title)).append("\r\n");
            sb.append("TRIGGER:-PT7H\r\n");
            sb.append("END:VALARM\r\n");
            sb.append("END:VEVENT\r\n");
        }

        // Final schedule-update reminders (one per exported trash type)
        for (UpdateReminder rem : reminders) {
            String start = rem.reminderDate().format(ICS_DATE);
            String end = rem.reminderDate().plusDays(1).format(ICS_DATE);
            String uid = start + "-" + rem.type().code + "-update@alytus-trash-calendar";
            String title = formatUpdateTitle(rem.type());
            String desc = "Paskutinė įkelta „" + formatTitle(rem.type()) + "“ data: "
                    + rem.finalPickupDate()
                    + ". Parsisiųskite naują PDF grafiką ir atnaujinkite kalendorių.";

            sb.append("BEGIN:VEVENT\r\n");
            sb.append("UID:").append(uid).append("\r\n");
            sb.append("DTSTAMP:").append(dtStamp).append("\r\n");
            sb.append("DTSTART;VALUE=DATE:").append(start).append("\r\n");
            sb.append("DTEND;VALUE=DATE:").append(end).append("\r\n");
            sb.append("SUMMARY:").append(escapeIcs(title)).append("\r\n");
            sb.append("COLOR:").append(CYAN_NAME).append("\r\n");
            sb.append("CATEGORIES:Šiukšlės\r\n");
            sb.append("DESCRIPTION:").append(escapeIcs(desc)).append("\r\n");

            sb.append("BEGIN:VALARM\r\n");
            sb.append("ACTION:DISPLAY\r\n");
            sb.append("DESCRIPTION:").append(escapeIcs(title + " (paskutinė data: " + rem.finalPickupDate() + ")")).append("\r\n");
            sb.append("TRIGGER:-PT7H\r\n");
            sb.append("END:VALARM\r\n");
            sb.append("END:VEVENT\r\n");
        }

        sb.append("END:VCALENDAR\r\n");
        Files.writeString(outputPath, sb.toString(), StandardCharsets.UTF_8);
    }

    public static List<UpdateReminder> buildFinalReminders(List<CollectionEvent> events, int daysBefore) {
        if (daysBefore < 0 || events.isEmpty()) {
            return List.of();
        }
        Map<TrashType, LocalDate> latestByType = new EnumMap<>(TrashType.class);
        for (CollectionEvent event : events) {
            latestByType.merge(event.type(), event.date(), (a, b) -> a.isAfter(b) ? a : b);
        }

        List<UpdateReminder> reminders = new ArrayList<>();
        for (Map.Entry<TrashType, LocalDate> entry : latestByType.entrySet()) {
            LocalDate finalDate = entry.getValue();
            reminders.add(new UpdateReminder(finalDate.minusDays(daysBefore), finalDate, entry.getKey()));
        }
        reminders.sort(Comparator.comparing(UpdateReminder::reminderDate).thenComparing(r -> r.type().id));
        return reminders;
    }

    public static String formatTitle(TrashType type) {
        return switch (type) {
            case MKA -> "Šiukšlės (Mišrios, MKA)";
            case MA -> "Šiukšlės (Maistas, MA)";
            case PLASTIKAS -> "Šiukšlės (Plastikas, PA)";
            case STIKLAS -> "Šiukšlės (Stiklas, STKL)";
        };
    }

    public static String formatUpdateTitle(TrashType type) {
        return switch (type) {
            case MKA -> "Atnaujinti grafiką! (Mišrios, MKA)";
            case MA -> "Atnaujinti grafiką! (Maistas, MA)";
            case PLASTIKAS -> "Atnaujinti grafiką! (Plastikas, PA)";
            case STIKLAS -> "Atnaujinti grafiką! (Stiklas, STKL)";
        };
    }

    private static String escapeIcs(String text) {
        return text.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\n", "\\n");
    }
}

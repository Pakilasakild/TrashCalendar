package lt.alytus.trash;

import lt.alytus.trash.IcsExporter.UpdateReminder;
import lt.alytus.trash.IcsHistoryReader.LoadedHistory;
import lt.alytus.trash.IcsHistoryReader.SplitResult;
import lt.alytus.trash.SmartScheduleParser.CollectionEvent;
import lt.alytus.trash.SmartScheduleParser.ScheduleRow;
import lt.alytus.trash.SmartScheduleParser.TrashType;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.nio.file.Path;
import java.util.*;
import java.util.List;

public class TrashCalendarGui extends JFrame {

    private record ScanOutput(List<ScheduleRow> rows, LoadedHistory history) {}

    private static final int[] REMINDER_OFFSETS = {0, 3, 7, 14, -1};

    private boolean isLithuanian = false;
    private boolean hasScanned = false;
    private boolean updatingCombos = false;
    private List<ScheduleRow> lastAllRows = List.of();
    private LoadedHistory previousHistory = LoadedHistory.empty();

    private final JComboBox<String> langCombo = new JComboBox<>(new String[]{"English", "Lietuvių"});
    private final JLabel langLabel = new JLabel();

    private final JTextField pdf1Field = new JTextField();
    private final JTextField pdf2Field = new JTextField();
    private final JTextField prevIcsField = new JTextField();
    private final JTextField regionField = new JTextField("");

    private final JLabel pdf1Label = new JLabel();
    private final JLabel pdf2Label = new JLabel();
    private final JLabel prevIcsLabel = new JLabel();
    private final JButton browse1Button = new JButton();
    private final JButton browse2Button = new JButton();
    private final JButton clear2Button = new JButton();
    private final JButton browsePrevButton = new JButton();
    private final JButton clearPrevButton = new JButton();

    private final JLabel regionLabel = new JLabel();
    private final JLabel updateReminderLabel = new JLabel();
    private final JComboBox<String> updateReminderCombo = new JComboBox<>();
    private final JLabel reminderLabel = new JLabel();

    private final TitledBorder filesBorder = new TitledBorder("");
    private final TitledBorder selectionBorder = new TitledBorder("");
    private final TitledBorder routesBorder = new TitledBorder("");
    private final TitledBorder previewBorder = new TitledBorder("");

    private final Map<TrashType, JCheckBox> typeCheckboxes = new EnumMap<>(TrashType.class);
    private final Map<TrashType, JComboBox<ScheduleRow>> routeCombos = new EnumMap<>(TrashType.class);

    private final JButton scanButton = new JButton();
    private final JButton exportButton = new JButton();
    private final JEditorPane previewArea = new JEditorPane("text/html", "");

    private File lastDirectory = new File(System.getProperty("user.home"), "Downloads");

    public TrashCalendarGui() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(780, 720));

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel topStack = new JPanel();
        topStack.setLayout(new BoxLayout(topStack, BoxLayout.Y_AXIS));
        topStack.add(buildLanguageBar());
        topStack.add(Box.createVerticalStrut(6));
        topStack.add(buildFilesPanel());
        topStack.add(Box.createVerticalStrut(8));
        topStack.add(buildSelectionPanel());
        topStack.add(Box.createVerticalStrut(8));
        topStack.add(buildRoutesPanel());

        root.add(topStack, BorderLayout.NORTH);
        root.add(buildPreviewPanel(), BorderLayout.CENTER);
        root.add(buildBottomBar(), BorderLayout.SOUTH);

        setContentPane(root);
        applyLanguage();
        pack();
        setLocationRelativeTo(null);
    }

    private String t(String en, String lt) {
        return isLithuanian ? lt : en;
    }

    private String typeLabel(TrashType type) {
        return switch (type) {
            case MKA -> t("Mixed Municipal Waste (MKA)", "Mišrios komunalinės atliekos (MKA)");
            case MA -> t("Food Waste (MA)", "Maisto atliekos (MA)");
            case PLASTIKAS -> t("Plastic & Packaging (PA)", "Plastikas ir pakuotės (PA)");
            case STIKLAS -> t("Glass Waste (STKL)", "Stiklo atliekos (STKL)");
        };
    }

    private int selectedUpdateReminderDays() {
        int idx = updateReminderCombo.getSelectedIndex();
        return (idx >= 0 && idx < REMINDER_OFFSETS.length) ? REMINDER_OFFSETS[idx] : 0;
    }

    private JPanel buildLanguageBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        langCombo.addActionListener(e -> {
            isLithuanian = (langCombo.getSelectedIndex() == 1);
            applyLanguage();
        });
        bar.add(langLabel);
        bar.add(langCombo);
        return bar;
    }

    private JPanel buildFilesPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(filesBorder);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 4, 4, 4);
        g.fill = GridBagConstraints.HORIZONTAL;

        addFileRow(panel, g, 0, pdf1Label, pdf1Field, browse1Button, null);
        browse1Button.addActionListener(e -> choosePdf(pdf1Field));

        addFileRow(panel, g, 1, pdf2Label, pdf2Field, browse2Button, clear2Button);
        browse2Button.addActionListener(e -> choosePdf(pdf2Field));
        clear2Button.addActionListener(e -> pdf2Field.setText(""));

        addFileRow(panel, g, 2, prevIcsLabel, prevIcsField, browsePrevButton, clearPrevButton);
        browsePrevButton.addActionListener(e -> choosePreviousCalendar());
        clearPrevButton.addActionListener(e -> {
            prevIcsField.setText("");
            previousHistory = LoadedHistory.empty();
            if (hasScanned) {
                refreshPreview();
            } else {
                showInitialMessage();
            }
        });

        return panel;
    }

    private void addFileRow(JPanel panel, GridBagConstraints g, int row,
                            JLabel label, JTextField field, JButton browseBtn, JButton clearBtn) {
        g.gridy = row;
        g.gridwidth = 1;
        g.gridx = 0; g.weightx = 0;
        panel.add(label, g);

        field.setEditable(false);
        g.gridx = 1; g.weightx = 1;
        panel.add(field, g);

        if (clearBtn != null) {
            g.gridx = 2; g.weightx = 0; g.gridwidth = 1;
            panel.add(browseBtn, g);
            g.gridx = 3; g.weightx = 0;
            panel.add(clearBtn, g);
        } else {
            g.gridx = 2; g.weightx = 0; g.gridwidth = 2;
            panel.add(browseBtn, g);
        }
    }

    private JPanel buildSelectionPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(selectionBorder);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0; g.weightx = 0; g.gridwidth = 1;
        panel.add(regionLabel, g);

        g.gridx = 1; g.weightx = 1;
        panel.add(regionField, g);

        JPanel checkGrid = new JPanel(new GridLayout(2, 2, 10, 4));
        for (TrashType type : TrashType.values()) {
            JCheckBox cb = new JCheckBox("", true);
            cb.addActionListener(e -> {
                updateRouteStates();
                if (hasScanned) refreshPreview();
            });
            typeCheckboxes.put(type, cb);
            checkGrid.add(cb);
        }

        g.gridx = 0; g.gridy = 1; g.gridwidth = 2; g.weightx = 1;
        panel.add(checkGrid, g);

        updateReminderCombo.addActionListener(e -> {
            if (!updatingCombos && hasScanned) refreshPreview();
        });
        g.gridx = 0; g.gridy = 2; g.gridwidth = 1; g.weightx = 0;
        panel.add(updateReminderLabel, g);

        g.gridx = 1; g.weightx = 1;
        panel.add(updateReminderCombo, g);

        return panel;
    }

    private JPanel buildRoutesPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(routesBorder);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        for (TrashType type : TrashType.values()) {
            g.gridy = row++;
            g.gridx = 0; g.weightx = 0;
            panel.add(new JLabel(type.id + ". " + type.code.toUpperCase() + ":"), g);

            JComboBox<ScheduleRow> combo = new JComboBox<>();
            combo.setEnabled(false);
            combo.addActionListener(e -> {
                if (!updatingCombos && hasScanned) refreshPreview();
            });
            routeCombos.put(type, combo);

            g.gridx = 1; g.weightx = 1;
            panel.add(combo, g);
        }
        return panel;
    }

    private JPanel buildPreviewPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(previewBorder);
        previewArea.setEditable(false);
        JScrollPane scroll = new JScrollPane(previewArea);
        scroll.setPreferredSize(new Dimension(720, 210));
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildBottomBar() {
        JPanel bar = new JPanel(new BorderLayout(10, 6));
        bar.add(reminderLabel, BorderLayout.WEST);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        scanButton.addActionListener(e -> runScan());
        exportButton.setEnabled(false);
        exportButton.addActionListener(e -> exportIcs());
        buttons.add(scanButton);
        buttons.add(exportButton);

        bar.add(buttons, BorderLayout.EAST);
        return bar;
    }

    private void applyLanguage() {
        setTitle(t("Alytus Trash Calendar Exporter", "Alytaus atliekų grafiko eksportuotojas"));
        langLabel.setText(t("Language:", "Kalba:"));

        filesBorder.setTitle(t("Input Files (PDF Schedules & Optional Previous Calendar)",
                "Įvesties failai (PDF grafikai ir nebūtinas ankstesnis kalendorius)"));
        selectionBorder.setTitle(t("Region, Trash Types & Update Reminder",
                "Vietovė, atliekų rūšys ir atnaujinimo priminimas"));
        routesBorder.setTitle(t("Matched Routes (choose the row matching your street)",
                "Rasti maršrutai (pasirinkite eilutę pagal savo gatvę)"));
        previewBorder.setTitle(t("Selected Route Details & Dates Preview",
                "Pasirinktų maršrutų informacija ir datų peržiūra"));

        pdf1Label.setText(t("PDF File 1:", "PDF failas 1:"));
        pdf2Label.setText(t("PDF File 2 (optional):", "PDF failas 2 (nebūtinas):"));
        prevIcsLabel.setText(t("Previous .ics / .zip (optional):", "Ankstesnis .ics / .zip (nebūtinas):"));

        browse1Button.setText(t("Browse...", "Naršyti..."));
        browse2Button.setText(t("Browse...", "Naršyti..."));
        browsePrevButton.setText(t("Browse...", "Naršyti..."));
        clear2Button.setText(t("Clear", "Valyti"));
        clearPrevButton.setText(t("Clear", "Valyti"));

        regionLabel.setText(t("Region stem (e.g. Daug, Butrimon):",
                "Vietovės šaknis (pvz. Daug, Butrimon):"));

        updateReminderLabel.setText(t("Final schedule-update reminder (per type):",
                "Priminimas atnaujinti grafiką (kiekvienai rūšiai):"));

        int prevIdx = Math.max(0, updateReminderCombo.getSelectedIndex());
        updatingCombos = true;
        try {
            updateReminderCombo.removeAllItems();
            updateReminderCombo.addItem(t("On final pickup day", "Paskutinę išvežimo dieną"));
            updateReminderCombo.addItem(t("3 days before final pickup", "Likus 3 d. iki paskutinės datos"));
            updateReminderCombo.addItem(t("7 days before final pickup", "Likus 7 d. iki paskutinės datos"));
            updateReminderCombo.addItem(t("14 days before final pickup", "Likus 14 d. iki paskutinės datos"));
            updateReminderCombo.addItem(t("Off (none)", "Išjungta (nėra)"));
            updateReminderCombo.setSelectedIndex(prevIdx);
        } finally {
            updatingCombos = false;
        }

        for (TrashType type : TrashType.values()) {
            typeCheckboxes.get(type).setText(type.id + ". " + typeLabel(type));
        }

        reminderLabel.setText(t("Reminder: 1 day before at 17:00  |  Color: Cyan",
                "Priminimas: likus 1 d., 17:00 val.  |  Spalva: žydra (cyan)"));
        scanButton.setText(t("1. Scan PDFs", "1. Nuskaityti PDF"));
        exportButton.setText(t("2. Export New (.ics)...", "2. Eksportuoti naują (.ics)..."));

        if (!hasScanned) {
            showInitialMessage();
        } else {
            refreshPreview();
        }

        revalidate();
        repaint();
    }

    private void showInitialMessage() {
        StringBuilder html = new StringBuilder();
        html.append(escapeHtml(t(
                "Pick your PDF file(s), optionally pick a previous .ics (or Google Calendar .zip) to skip duplicates, enter your region stem, and click '1. Scan PDFs'.",
                "Pasirinkite PDF failą (-us), jei norite – pridėkite ankstesnį .ics (arba Google Calendar .zip) dublikatams praleisti, įveskite vietovės šaknį ir spauskite „1. Nuskaityti PDF“."
        )));
        if (!previousHistory.isEmpty()) {
            html.append("<br><br><b>").append(escapeHtml(formatHistoryStatus())).append("</b>");
        }
        setPreviewHtml(html.toString());
    }

    private String formatHistoryStatus() {
        return String.format(
                t("Previous calendar loaded (%s): %d existing trash event(s) found (out of %d total events).",
                        "Įkeltas ankstesnis kalendorius (%s): rasta %d esamų šiukšlių įrašų (iš %d visų įrašų)."),
                previousHistory.sourceName(),
                previousHistory.trashEventsFound(),
                previousHistory.totalEventsScanned()
        );
    }

    private void choosePdf(JTextField targetField) {
        JFileChooser chooser = new JFileChooser(lastDirectory);
        chooser.setFileFilter(new FileNameExtensionFilter(
                t("PDF Schedules (*.pdf)", "PDF grafikai (*.pdf)"), "pdf"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File selected = chooser.getSelectedFile();
            lastDirectory = selected.getParentFile();
            targetField.setText(selected.getAbsolutePath());
        }
    }

    private void choosePreviousCalendar() {
        JFileChooser chooser = new JFileChooser(lastDirectory);
        chooser.setFileFilter(new FileNameExtensionFilter(
                t("Calendar Export (*.ics, *.zip)", "Kalendoriaus failas (*.ics, *.zip)"), "ics", "zip"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File selected = chooser.getSelectedFile();
            lastDirectory = selected.getParentFile();
            try {
                previousHistory = IcsHistoryReader.load(selected);
                prevIcsField.setText(selected.getAbsolutePath());
                if (hasScanned) {
                    refreshPreview();
                } else {
                    showInitialMessage();
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this,
                        t("Could not read previous calendar file: ", "Nepavyko nuskaityti ankstesnio kalendoriaus failo: ")
                                + ex.getMessage(),
                        t("Read Error", "Nuskaitymo klaida"), JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void runScan() {
        List<File> pdfs = new ArrayList<>();
        if (!pdf1Field.getText().isBlank()) pdfs.add(new File(pdf1Field.getText()));
        if (!pdf2Field.getText().isBlank()) pdfs.add(new File(pdf2Field.getText()));
        File prevFile = prevIcsField.getText().isBlank() ? null : new File(prevIcsField.getText());

        String region = regionField.getText().trim();
        if (pdfs.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    t("Please choose at least one PDF file.", "Pasirinkite bent vieną PDF failą."),
                    t("Missing PDF", "Nepasirinktas PDF"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (region.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    t("Please enter a region/village stem (e.g. Simn).", "Įveskite vietovės šaknį (pvz., Simn)."),
                    t("Missing Region", "Neįvesta vietovė"), JOptionPane.WARNING_MESSAGE);
            return;
        }

        scanButton.setEnabled(false);
        exportButton.setEnabled(false);
        setPreviewHtml(escapeHtml(t("Scanning PDF tables... please wait.", "Nuskaitomos PDF lentelės... prašome palaukti.")));

        new SwingWorker<ScanOutput, Void>() {
            @Override
            protected ScanOutput doInBackground() throws Exception {
                List<ScheduleRow> rows = SmartScheduleParser.parseAll(pdfs);
                LoadedHistory hist = (prevFile != null) ? IcsHistoryReader.load(prevFile) : LoadedHistory.empty();
                return new ScanOutput(rows, hist);
            }

            @Override
            protected void done() {
                scanButton.setEnabled(true);
                try {
                    ScanOutput output = get();
                    lastAllRows = output.rows();
                    previousHistory = output.history();
                    hasScanned = true;
                    populateMatches(region);
                } catch (Exception ex) {
                    setPreviewHtml(escapeHtml(t("Failed to read files:\n", "Nepavyko nuskaityti failų:\n") + ex.getMessage())
                            .replace("\n", "<br>"));
                    JOptionPane.showMessageDialog(TrashCalendarGui.this,
                            t("Error parsing files: ", "Klaida nuskaitant failus: ") + ex.getMessage(),
                            t("Parse Error", "Nuskaitymo klaida"), JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void populateMatches(String region) {
        updatingCombos = true;
        try {
            for (TrashType type : TrashType.values()) {
                JComboBox<ScheduleRow> combo = routeCombos.get(type);
                combo.removeAllItems();

                List<ScheduleRow> matches = SmartScheduleParser.findMatches(lastAllRows, type, region);
                for (ScheduleRow match : matches) {
                    combo.addItem(match);
                }
            }
        } finally {
            updatingCombos = false;
        }

        updateRouteStates();
        refreshPreview();
    }

    private void updateRouteStates() {
        boolean anyExportable = false;
        for (TrashType type : TrashType.values()) {
            boolean checked = typeCheckboxes.get(type).isSelected();
            JComboBox<ScheduleRow> combo = routeCombos.get(type);
            boolean hasItems = combo.getItemCount() > 0;
            combo.setEnabled(checked && hasItems);
            if (checked && hasItems) {
                anyExportable = true;
            }
        }
        exportButton.setEnabled(anyExportable);
    }

    private List<CollectionEvent> collectSelectedEvents() {
        List<CollectionEvent> events = new ArrayList<>();
        for (TrashType type : TrashType.values()) {
            if (!typeCheckboxes.get(type).isSelected()) continue;
            ScheduleRow selected = (ScheduleRow) routeCombos.get(type).getSelectedItem();
            if (selected != null) {
                events.addAll(selected.toEvents());
            }
        }
        events.sort(Comparator.comparing(CollectionEvent::date).thenComparing(e -> e.type().id));
        return events;
    }

    private void refreshPreview() {
        StringBuilder html = new StringBuilder();

        if (!previousHistory.isEmpty()) {
            html.append("<b>").append(escapeHtml(formatHistoryStatus())).append("</b><br><br>");
        }

        html.append("<b>").append(escapeHtml(t("Scan summary:", "Nuskaitymo suvestinė:"))).append("</b><br>");
        for (TrashType type : TrashType.values()) {
            long totalInPdf = lastAllRows.stream().filter(r -> r.type() == type).count();
            int matchedCount = routeCombos.get(type).getItemCount();
            String line = String.format(
                    t("  %s: %d matching route(s) (of %d detected)",
                            "  %s: %d atitinkantys (-is) maršrutai (-as) (iš %d aptiktų)"),
                    typeLabel(type), matchedCount, totalInPdf);
            html.append(escapeHtml(line)).append("<br>");
        }
        html.append("<br>");

        List<CollectionEvent> selectedEvents = collectSelectedEvents();
        for (TrashType type : TrashType.values()) {
            if (!typeCheckboxes.get(type).isSelected()) continue;
            ScheduleRow selected = (ScheduleRow) routeCombos.get(type).getSelectedItem();
            if (selected != null) {
                html.append("<b>[").append(escapeHtml(typeLabel(type)))
                        .append(" — ").append(selected.totalDates())
                        .append(escapeHtml(t(" dates]", " d.]"))).append("</b><br>");
                html.append(escapeHtml(selected.regionText())).append("<br><br>");
            }
        }

        if (selectedEvents.isEmpty()) {
            html.append(escapeHtml(t("No routes selected for export.", "Nepasirinktas nė vienas maršrutas eksportavimui.")));
        } else {
            SplitResult split = IcsHistoryReader.split(selectedEvents, previousHistory);
            List<UpdateReminder> reminders = IcsExporter.buildFinalReminders(
                    split.newEvents(), selectedUpdateReminderDays());

            if (!previousHistory.isEmpty()) {
                html.append("<b>").append(escapeHtml(String.format(
                        t("New .ics preview: %d new event(s), %d already in previous calendar (crossed out):",
                                "Naujo .ics peržiūra: %d nauji (-ų) įrašai (-ų), %d jau yra ankstesniame kalendoriuje (perbraukti):"),
                        split.newEvents().size(), split.skippedEvents().size()))).append("</b><br>");
            } else {
                html.append("<b>").append(escapeHtml(String.format(
                        t("New .ics preview: %d event(s) (no previous .ics loaded):",
                                "Naujo .ics peržiūra: %d įrašai (-ų) (ankstesnis .ics neįkeltas):"),
                        selectedEvents.size()))).append("</b><br>");
            }

            Set<String> existingKeys = previousHistory.existingKeys();
            for (CollectionEvent event : selectedEvents) {
                String line = event.date() + " — " + IcsExporter.formatTitle(event.type());
                if (existingKeys.contains(IcsHistoryReader.keyOf(event))) {
                    html.append("<s style='color:#888888;'>").append(escapeHtml(line)).append("</s>")
                            .append(" <span style='color:#888888;'>")
                            .append(escapeHtml(t("[already in .ics]", "[jau yra .ics]")))
                            .append("</span><br>");
                } else {
                    html.append(escapeHtml(line)).append("<br>");
                }
            }

            if (!reminders.isEmpty()) {
                html.append("<br><b style='color:#00796B;'>")
                        .append(escapeHtml(String.format(
                                t("Final update reminders added (%d):", "Pridėti galutiniai atnaujinimo priminimai (%d):"),
                                reminders.size())))
                        .append("</b><br>");
                for (UpdateReminder rem : reminders) {
                    String remLine = rem.reminderDate() + " — " + IcsExporter.formatUpdateTitle(rem.type())
                            + " (" + t("last pickup: ", "paskutinė data: ") + rem.finalPickupDate() + ")";
                    html.append("<span style='color:#00796B;'>").append(escapeHtml(remLine)).append("</span><br>");
                }
            }
        }

        setPreviewHtml(html.toString());
    }

    private void setPreviewHtml(String bodyContent) {
        previewArea.setText("<html><body style='font-family:monospace;font-size:10pt;margin:4px;'>"
                + bodyContent + "</body></html>");
        previewArea.setCaretPosition(0);
    }

    private void exportIcs() {
        List<CollectionEvent> allSelected = collectSelectedEvents();
        if (allSelected.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    t("No matching dates selected to export.", "Nepasirinkta jokių datų eksportavimui."),
                    t("Nothing to Export", "Nėra ko eksportuoti"), JOptionPane.WARNING_MESSAGE);
            return;
        }

        SplitResult split = IcsHistoryReader.split(allSelected, previousHistory);
        List<CollectionEvent> toExport = split.newEvents();
        int skippedCount = split.skippedEvents().size();

        if (toExport.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    String.format(t(
                                    "All %d selected dates already exist in %s.\nNothing new to export.",
                                    "Visos %d pasirinktos datos jau yra faile %s.\nNaujų datų nėra."),
                            skippedCount, previousHistory.sourceName()),
                    t("No New Dates", "Naujų datų nėra"), JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        int updateDays = selectedUpdateReminderDays();
        int reminderCount = IcsExporter.buildFinalReminders(toExport, updateDays).size();

        String safeName = SmartScheduleParser.normalize(regionField.getText()).replaceAll("[^a-z0-9]+", "_");
        String defaultName = previousHistory.isEmpty()
                ? "trash_" + safeName + ".ics"
                : "trash_" + safeName + "_new.ics";

        JFileChooser saver = new JFileChooser(lastDirectory);
        saver.setSelectedFile(new File(lastDirectory, defaultName));
        saver.setFileFilter(new FileNameExtensionFilter(
                t("iCalendar File (*.ics)", "iCalendar failas (*.ics)"), "ics"));

        if (saver.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File out = saver.getSelectedFile();
            if (!out.getName().toLowerCase(Locale.ROOT).endsWith(".ics")) {
                out = new File(out.getParentFile(), out.getName() + ".ics");
            }
            try {
                IcsExporter.writeIcs(toExport, Path.of(out.toURI()), regionField.getText().trim(), updateDays);

                String reminderSuffix = (reminderCount > 0)
                        ? String.format(t(" + %d final update reminder(s)", " + %d atnaujinimo priminimai (-ų)"), reminderCount)
                        : "";

                String message = (skippedCount > 0)
                        ? String.format(t("Exported %d new event(s)%s (%d duplicate(s) skipped) to:\n%s",
                                "Eksportuota %d naujų įrašų%s (%d dublikatai praleisti) į:\n%s"),
                        toExport.size(), reminderSuffix, skippedCount, out.getAbsolutePath())
                        : String.format(t("Exported %d event(s)%s to:\n%s",
                                "Eksportuota %d įrašų%s į:\n%s"),
                        toExport.size(), reminderSuffix, out.getAbsolutePath());

                JOptionPane.showMessageDialog(this, message,
                        t("Export Successful", "Eksportavimas sėkmingas"), JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this,
                        t("Failed to save file: ", "Nepavyko išsaugoti failo: ") + ex.getMessage(),
                        t("Export Error", "Eksportavimo klaida"), JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new TrashCalendarGui().setVisible(true));
    }
}

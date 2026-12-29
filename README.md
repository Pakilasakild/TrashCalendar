# Alytus Trash Schedule Exporter

**English** | [Lietuvių](README.lt.md)

[![Download EXE](https://img.shields.io/github/v/release/Pakilasakild/TrashCalendar?label=Download%20EXE&color=00BCD4)](https://github.com/Pakilasakild/TrashCalendar/releases/latest)
[![Java 17+](https://img.shields.io/badge/Java-17%2B-ED8B00?style=flat&logo=openjdk&logoColor=white)](https://adoptium.net/)
[![Gradle](https://img.shields.io/badge/Gradle-Build-02303A?style=flat&logo=gradle&logoColor=white)](https://gradle.org/)
[![Apache PDFBox](https://img.shields.io/badge/Apache-PDFBox-D22128?style=flat&logo=apache&logoColor=white)](https://pdfbox.apache.org/)
[![tabula-java](https://img.shields.io/badge/Tabula-Java-4CAF50?style=flat&logo=github&logoColor=white)](https://github.com/tabulapdf/tabula-java)
[![Launch4j](https://img.shields.io/badge/Windows-EXE%20(Launch4j)-0078D6?style=flat&logo=windows&logoColor=white)](https://launch4j.sourceforge.net/)

A Windows desktop application that automatically parses Alytus District municipal waste collection schedules (PDF) and converts them into a standard [RFC 5545](https://datatracker.ietf.org/doc/html/rfc5545) `.ics` (iCalendar) file ready to import into **Google Calendar** or **Samsung Calendar**.

---

## ⚙️ Features

- **Automated PDF Table Parsing** – Processes 1 or 2 schedule PDFs in any order and detects all four waste categories:
  - Mixed Municipal Waste (**MKA**)
  - Food Waste (**MA**)
  - Plastic & Packaging (**PA**)
  - Glass Waste (**STKL**)
- **Accent-Insensitive Region Search** – Search by region stem without Lithuanian diacritics or endings (e.g., `Simn`, `Daug`, `Butrimon`). When a locality spans multiple routes, you can pick the exact street row for each waste type independently.
- **Single Unified `.ics` Export** – Combines all selected dates into one `.ics` file as all-day events with cyan (`#00BCD4` / `cyan`) color metadata and an automatic reminder set for **1 day before at 17:00**.
- **Duplicate Filtering (`.ics` / `.zip`)** – Load a previous year's `.ics` export or a direct **Google Calendar** `.zip` archive to compare dates in memory; already-imported dates are crossed out in the preview and excluded from the new `.ics` file.
- **Final Schedule-Update Reminders** – Automatically appends an update reminder (`Atnaujinti grafiką!`) per exported waste type, scheduled on the final collection date or 3, 7, or 14 days prior (optional).
- **Bilingual Interface** – Launches in **Lithuanian** by default with an instant **English** toggle in the top-right corner.
- **Portable Single-File Executable** – Packages into a standalone Windows `.exe` via [Launch4j](https://launch4j.sourceforge.net/) with no sidecar config files.

---

## 📅 Exported Event Format

| Waste Type | Calendar Event Title (`SUMMARY`) | Final Update Reminder Title | Default Alert |
| :--- | :--- | :--- | :--- |
| **MKA** | `Šiukšlės (Mišrios, MKA)` | `Atnaujinti grafiką! (Mišrios, MKA)` | 1 day before, 17:00 |
| **MA** | `Šiukšlės (Maistas, MA)` | `Atnaujinti grafiką! (Maistas, MA)` | 1 day before, 17:00 |
| **PA** | `Šiukšlės (Plastikas, PA)` | `Atnaujinti grafiką! (Plastikas, PA)` | 1 day before, 17:00 |
| **STKL** | `Šiukšlės (Stiklas, STKL)` | `Atnaujinti grafiką! (Stiklas, STKL)` | 1 day before, 17:00 |

---

## 🛠️ Tech Stack & Project Structure

- **[Java 17+ (OpenJDK / Temurin)](https://adoptium.net/)** – Swing GUI, `record` types, and `java.time` API
- **[Gradle](https://gradle.org/)** – Build automation, dependency management, and Fat JAR packaging
- **[Apache PDFBox](https://pdfbox.apache.org/)** – PDF page text extraction and year detection
- **[tabula-java](https://github.com/tabulapdf/tabula-java)** – Structured table row and column extraction
- **[Launch4j](https://launch4j.sourceforge.net/)** – Wrapping the Fat JAR into a native Windows `.exe`

```text
src/main/java/lt/alytus/trash/
├── TrashCalendarGui.java      # Swing UI (LT/EN), route selectors, and HTML preview
├── SmartScheduleParser.java   # PDF table, month, date, and waste-type parser
├── IcsHistoryReader.java      # In-memory .ics and Google Calendar .zip deduplication reader
└── IcsExporter.java           # RFC 5545 .ics, VALARM, and final update reminder generator
```

---

## 🚀 Usage

1. Launch `TrashCalendar.exe` (or run `TrashCalendarGui` from your IDE).
2. Select 1 or 2 Alytus waste schedule **PDF files**.
3. *(Optional)* Select a previous `.ics` file or a **Google Calendar** export `.zip` to skip overlapping dates (such as December–January transitions).
4. Enter your **region stem** (e.g., `Simn`), check the waste types you need, and choose when to place the final schedule-update reminder.
5. Click **1. Scan PDFs** and verify that the dropdowns match your street route for each waste type.
6. Review the upcoming (and crossed-out duplicate) dates in the preview box, then click **2. Export New (.ics)...**.

---

## 📲 Importing to Your Calendar

### Google Calendar (Recommended on Desktop)
1. Open [calendar.google.com](https://calendar.google.com), click **`+` → Create new calendar** next to **Other calendars**, name it `Šiukšlės`, and assign a cyan color.
2. Open the new calendar's **Settings and sharing → All-day event notifications** and add a notification for **1 day before at 17:00** *(Google Calendar often ignores embedded `VALARM` reminders when importing `.ics` files into secondary calendars)*.
3. Go to **Settings → Import & export**, select your `.ics` file, set **Add to calendar** to **`Šiukšlės`**, and click **Import**.

### Samsung Calendar (Directly on Phone)
1. Transfer the generated `.ics` file to your phone.
2. To route events into a dedicated cyan calendar, temporarily set it under **Samsung Calendar → Settings → Default calendar**.
3. Open the `.ics` file from **My Files** and tap **Save to calendar**.

---

## 💻 Building from Source

### Prerequisites
- **[JDK 17 or newer](https://adoptium.net/)** (Eclipse Temurin or any OpenJDK distribution)
- **[Launch4j](https://launch4j.sourceforge.net/)** *(optional — only needed to build the `.exe` wrapper)*

### Build the Fat JAR

```powershell
git clone [https://github.com/Pakilasakild/TrashCalendar.git](https://github.com/Pakilasakild/TrashCalendar.git)
cd TrashCalendar
.\gradlew fatJar
```

The standalone JAR with all dependencies is created at:

```text
build\libs\TrashCalendar-1.0.0-all.jar
```

### Package as a Single `.exe` with Launch4j
1. Open **[Launch4j](https://launch4j.sourceforge.net/)**.
2. Under the **Basic** tab:
   - **Output file:** enter the target path for the new executable (e.g., `TrashCalendar.exe`).
   - **Jar:** select `build\libs\TrashCalendar-1.0.0-all.jar`.
3. Under the **JRE** tab:
   - **Min JRE version:** enter `17`.
4. Click **Build wrapper** (gear icon) in the toolbar and save the `.xml` configuration file.

---

## 📄 License

Distributed under the MIT License. See `LICENSE` for more information.

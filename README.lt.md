# Alytaus atliekų grafiko eksportuotojas

[English](README.md) | **Lietuvių**

[![Atsisiųsti EXE](https://img.shields.io/github/v/release/Pakilasakild/TrashCalendar?label=Atsisi%C5%B3sti%20EXE&color=00BCD4)](https://github.com/Pakilasakild/TrashCalendar/releases/latest)
[![Java 17+](https://img.shields.io/badge/Java-17%2B-ED8B00?style=flat&logo=openjdk&logoColor=white)](https://adoptium.net/)
[![Gradle](https://img.shields.io/badge/Gradle-Build-02303A?style=flat&logo=gradle&logoColor=white)](https://gradle.org/)
[![Apache PDFBox](https://img.shields.io/badge/Apache-PDFBox-D22128?style=flat&logo=apache&logoColor=white)](https://pdfbox.apache.org/)
[![tabula-java](https://img.shields.io/badge/Tabula-Java-4CAF50?style=flat&logo=github&logoColor=white)](https://github.com/tabulapdf/tabula-java)
[![Launch4j](https://img.shields.io/badge/Windows-EXE%20(Launch4j)-0078D6?style=flat&logo=windows&logoColor=white)](https://launch4j.sourceforge.net/)

Darbalaukio aplikacija, skirta automatizuotam Alytaus rajono atliekų išvežimo grafikų (PDF) nuskaitymui ir konvertavimui į standartinį [RFC 5545](https://datatracker.ietf.org/doc/html/rfc5545) `.ics` (iCalendar) formatą, pritaikytą importavimui į **Google Calendar** bei **Samsung Calendar**.

---

## ⚙️ Funkcionalumas

- **Automatinė PDF lentelių analizė** – vienu metu apdoroja 1 arba 2 grafiko PDF failus bet kokia tvarka ir atpažįsta visas keturias atliekų rūšis:
  - Mišrios komunalinės atliekos (**MKA**)
  - Maisto atliekos (**MA**)
  - Plastikas ir pakuotės (**PA**)
  - Stiklo atliekos (**STKL**)
- **Paieška pagal vietovės šaknį** – palaikoma paieška be diakritinių ženklų ar galūnių (pvz., `Simn`, `Daug`, `Butrimon`). Esant keliems tos pačios vietovės maršrutams, kiekvienai atliekų rūšiai galima pasirinkti tikslią gatvės eilutę.
- **Vieningas `.ics` eksportas** – visi įvykiai sujungiami į vieną failą kaip visos dienos įrašai su žydros spalvos (`#00BCD4` / `cyan`) metaduomenimis ir automatiniu priminimu **likus 1 dienai, 17:00 val.**
- **Dublikatų filtravimas (`.ics` / `.zip`)** – įkėlus ankstesnių metų `.ics` failą arba tiesioginį **Google Calendar** eksporto `.zip` archyvą, programa operatyviojoje atmintyje patikrina jau esamus įrašus, peržiūroje juos pažymi perbraukimu ir į naują `.ics` įtraukia tik naujas datas.
- **Grafiko atnaujinimo priminimai** – kiekvienai eksportuojamai atliekų rūšiai automatiškai pridedamas atskiras priminimas (`Atnaujinti grafiką!`), nustatomas paskutinę išvežimo dieną arba likus 3, 7 ar 14 dienų iki jos (funkciją galima išjungti).
- **Dvikalbė vartotojo sąsaja** – numatytoji kalba yra **lietuvių**, su galimybe bet kada persijungti į **anglų** kalbą.
- **Perkeliamas vykdomasis failas** – programa sukuriama kaip vienas savarankiškas Windows `.exe` failas per [Launch4j](https://launch4j.sourceforge.net/), nenaudojantis papildomų konfigūracijos failų.

---

## 📅 Eksportuojamų įrašų formatas

| Atliekų rūšis | Įvykio pavadinimas kalendoriuje | Galutinis atnaujinimo priminimas | Priminimo laikas |
| :--- | :--- | :--- | :--- |
| **MKA** | `Šiukšlės (Mišrios, MKA)` | `Atnaujinti grafiką! (Mišrios, MKA)` | Likus 1 d., 17:00 val. |
| **MA** | `Šiukšlės (Maistas, MA)` | `Atnaujinti grafiką! (Maistas, MA)` | Likus 1 d., 17:00 val. |
| **PA** | `Šiukšlės (Plastikas, PA)` | `Atnaujinti grafiką! (Plastikas, PA)` | Likus 1 d., 17:00 val. |
| **STKL** | `Šiukšlės (Stiklas, STKL)` | `Atnaujinti grafiką! (Stiklas, STKL)` | Likus 1 d., 17:00 val. |

---

## 🛠️ Technologijos ir projekto struktūra

- **[Java 17+ (OpenJDK / Temurin)](https://adoptium.net/)** – Swing GUI, `record` tipai ir `java.time`
- **[Gradle](https://gradle.org/)** – projekto surinkimui, priklausomybių valdymui ir Fat JAR kūrimui
- **[Apache PDFBox](https://pdfbox.apache.org/)** – PDF puslapių teksto bei metų išgavimui
- **[tabula-java](https://github.com/tabulapdf/tabula-java)** – lentelių struktūros (eilučių ir stulpelių) atpažinimui
- **[Launch4j](https://launch4j.sourceforge.net/)** – vieno Windows `.exe` failo sukūrimui iš Fat JAR

```text
src/main/java/lt/alytus/trash/
├── TrashCalendarGui.java      # Grafinė sąsaja (LT/EN), maršrutų pasirinkimas ir HTML peržiūra
├── SmartScheduleParser.java   # PDF lentelių, mėnesių, datų ir atliekų rūšių analizatorius
├── IcsHistoryReader.java      # Ankstesnių .ics ir Google Calendar .zip failų skaitytuvas
└── IcsExporter.java           # RFC 5545 .ics failo, priminimų ir galutinių įspėjimų generatorius
```

---

## 🚀 Naudojimo instrukcija

1. Paleiskite `TrashCalendar.exe` (arba programą per IDE).
2. Pasirinkite 1 arba 2 atliekų išvežimo grafikų **PDF failus**.
3. *(Nebūtina)* Nurodykite ankstesnių metų `.ics` arba iš Google Calendar eksportuotą `.zip` failą, kad nebūtų dubliuojamos persidengiančios datos (pvz., metų sandūroje).
4. Įveskite **vietovės šaknį** (pvz., `Simn`), pažymėkite norimas atliekų rūšis ir pasirinkite grafiko atnaujinimo priminimo laiką.
5. Paspauskite **„1. Nuskaityti PDF“** ir išskleidžiamuose sąrašuose patikrinkite, ar parinktas tikslus jūsų gatvės maršrutas.
6. Peržiūros lange patikrinkite sugeneruotas naujas (bei perbrauktas jau esamas) datas ir paspauskite **„2. Eksportuoti naują (.ics)...“**.

---

## 📲 Importavimas į kalendorių

### Google Calendar (kompiuteryje)
1. Atsidarykite [calendar.google.com](https://calendar.google.com) ir kairėje skiltyje prie **Kiti kalendoriai** pasirinkite **`+` → Sukurti naują kalendorių** (pvz., `Šiukšlės`) bei priskirkite žydrą spalvą.
2. Naujo kalendoriaus nustatymuose, skiltyje **Visos dienos įvykių pranešimai**, pridėkite pranešimą **likus 1 dienai, 17:00 val.** *(importuojant `.ics` failus Google Calendar dažnai ignoruoja faile įrašytus `VALARM` priminimus)*.
3. Eikite į **Nustatymai → Importuoti ir eksportuoti**, pasirinkite sugeneruotą `.ics` failą, nurodykite paskirties kalendorių **`Šiukšlės`** ir paspauskite **Importuoti**.

### Samsung Calendar (tiesiogiai telefone)
1. Perkelkite sugeneruotą `.ics` failą į telefoną.
2. Jei norite importuoti į atskirą žydrą kalendorių, programėlėje **Samsung Calendar → Nustatymai → Numatytasis kalendorius** laikinai pasirinkite savo sukurtą kalendorių.
3. Atidarykite `.ics` failą per **Mano failai (My Files)** ir patvirtinkite veiksmą **Įrašyti į kalendorių**.

---

## 💻 Kompiliavimas ir surinkimas

### Reikalavimai
- **[JDK 17 arba naujesnė versija](https://adoptium.net/)** (Eclipse Temurin ar bet kuris kitas OpenJDK)
- **[Launch4j](https://launch4j.sourceforge.net/)** *(reikalingas tik kuriant `.exe` failą)*

### Fat JAR sukūrimas

```powershell
git clone [https://github.com/Pakilasakild/TrashCalendar.git](https://github.com/Pakilasakild/TrashCalendar.git)
cd TrashCalendar
.\gradlew fatJar
```

Surinktas JAR archyvas su visomis priklausomybėmis sukuriamas adresu:

```text
build\libs\TrashCalendar-1.0.0-all.jar
```

### Vieno `.exe` failo sukūrimas su Launch4j
1. Paleiskite **[Launch4j](https://launch4j.sourceforge.net/)**.
2. Skiltyje **Basic**:
   - **Output file:** nurodykite naujo vykdomojo failo kelią, pvz., `TrashCalendar.exe`.
   - **Jar:** pasirinkite `build\libs\TrashCalendar-1.0.0-all.jar`.
3. Skiltyje **JRE**:
   - **Min JRE version:** įrašykite `17`.
4. Viršutinėje įrankių juostoje pasirinkite **Build wrapper** ir išsaugokite konfigūracijos `.xml` failą.

---

## 📄 Licencija

Platinama pagal MIT licenciją. Daugiau informacijos rasite faile `LICENSE`.

# VS Code Look – Spezifikation

Plugin für NetBeans 31 (FlatLaf Dark), das die IDE wie VS Code (Dark Modern) aussehen und sich verhalten lässt.
Modul: `ide/vscode-look`, Code-Name `io.github.chris2011.netbeans.plugins.vscodelook`.

Status: `[x]` fertig und geprüft · `[~]` gebaut, noch nicht im IDE geprüft · `[ ]` offen

## 0. Grundregeln

Status: `[x]` umgesetzt und getestet, `[~]` umgesetzt, nur teilweise geprüft, `[ ]` offen, `[—]` bewusst nicht
umgesetzt (nur mit Hacks möglich), die Begründung steht dabei.

- [x] Keine Reflection und keine Hacks. Kernmodule werden **nicht kopiert**, weil alle nötigen Teile öffentliche APIs haben:
  Window System, Explorer-Views, Projects/Queries, `libs.git`, Diff, Options. Explorer, Suche und Source Control sind
  deshalb eigene Views auf diesen APIs. Eine Kopie wäre nur nötig, wenn eine Funktion ausschließlich hinter Friend-APIs
  läge (geprüft: nur die Favorites-API, Lösung über `config/Favorites`).
- [x] **Deinstallieren oder Deaktivieren stellt den Urzustand her** (Abschnitt 4).
- [x] **Hell und dunkel**: Jeder Theme-Key gibt es als `[dark]` (VS Code Dark Modern) und `[light]` (VS Code Light 2026).
  FlatLaf wählt den passenden Satz, sobald in NetBeans zwischen FlatLaf Light und Dark gewechselt wird.

## 1. Theme (FlatLaf + Editor-Farben)

- [x] `config/LookAndFeel/FlatLaf.properties` mit der Palette von VS Code Dark Modern
  (Chrome `#181818`, Editor `#1F1F1F`, Rahmen `#2B2B2B`, Akzent `#0078D4`, Text `#CCCCCC`).
- [x] Editor-Tabs: inaktiv `#181818`, aktiv `#1F1F1F` mit blauer Linie oben. Panel-Tabs mit Unterstrich unten.
- [x] Menüs, Buttons, Eingabefelder, Scrollbars (eckig, ohne Pfeile), Bäume (22 px), Tooltips, Output, Diff- und Git-Farben.
- [x] Editor-Profil `FlatLafDark`: Syntax wie Dark+ (Keywords `#569CD6`, Strings `#CE9178`, Kommentare `#6A9955`,
  Methoden `#DCDCAA`, Typen `#4EC9B0`, Variablen `#9CDCFE`). Dazu Auswahl, aktuelle Zeile und Zeilennummern.
  Eigene Dateien für Java, JavaScript und PHP.
- [x] Light: `[light]`-Keys mit der Palette von **Light 2026**, VS Codes aktuellem hellen Standard-Theme (Chrome `#FAFAFD`,
  Editor `#FFFFFF`, Rahmen `#E4E5E6`, Akzent `#0069CC`, Text `#202020`, Listenauswahl `#D6D6D8`, Menüauswahl `#E1EBF8`,
  Textauswahl `#BFD9F2`, Linie am aktiven Tab schwarz). Werte aus `2026-light.json` einer VS-Code-Installation,
  durchscheinende Farben vorab verrechnet. Abweichung: Haken in Checkboxen blau, damit „an“ gut zu sehen ist.
  Gedrückte Werkzeugleisten-Knöpfe haben eigene Keys (`ToggleButton.toolbar.selected*`): FlatLaf nahm im hellen Modus das
  satte Blau der Umschalter mit dunkler Schrift. `LightContrastTest` prüft die Lesbarkeit in beiden Modi.
- [x] Editor-Profil `FlatLafLight` mit Light+ (Keywords `#0000FF`, Steuerfluss `#AF00DB`, Strings `#A31515`, Kommentare `#008000`,
  Zahlen `#098658`, Typen `#267F99`, Methoden `#795E26`, Variablen `#001080`).
- [x] Die eigenen Komponenten (Activity Bar, Abschnitte, Suche, Source Control) nehmen ihre Farben aus `UIManager`
  (`ActivityBar.*`, `SideBarSectionHeader.background`, `VSCodeLook.*`). Ohne diese Keys greift ein Fallback je nach
  `nb.dark.theme`. Bei einem LaF-Wechsel zur Laufzeit folgen sie über `updateUI` und das Neuzeichnen.
- [x] Das Plugin liefert die Dateien aus. Die Installation läuft einmal pro `ThemeInstaller.VERSION`.
  Danach erscheint eine Benachrichtigung „Neustart“.
- [x] UI-Schrift `defaultFont = 14 "Segoe UI"` (VS Code nutzt 13 px; NetBeans ist dichter, deshalb eine Stufe größer).
  Theme-Version 3: bestehende Installationen bekommen die Datei beim nächsten Start.

### 1.1 Abgerundete Panes (wie die aktuelle VS Code-Version)
Vorlage: neues VS Code-Fenster (1.150): Seitenleiste, Editor, Panel und Secondary Side Bar sind Karten mit runden
Ecken (Radius ~6 px) und ~4 px Abstand auf dem Fensterrahmen.
- [x] `RoundedPanes`: eigener Rahmen für die Fenster-Container über die öffentlichen UI-Keys der NetBeans-Tabcontrol
  (`TabbedContainer.view/editor/sliding.outerBorder`), keine Reflection. Gesetzt in `restored()`, bevor das Window
  System die Panes baut; Deinstallation entfernt die Keys und aktualisiert die UI.
- [x] Der Rahmen malt Lücke (Rahmenfarbe), Karte und 1 px Linie; der Inhalt beginnt innerhalb der Rundung und
  verdeckt die Ecken nicht. Theme-Keys: `VSCodeLook.pane.frame`, `.background`, `.border`, `.arc` (12), `.gap` (2 je Seite).
- [x] NetBeans' eckige Inhaltslinie (`TabbedContainer.*.contentBorder`) ist leer, sonst doppelte Linie in der Karte.
- [x] Editor: die Editor-Tabs kommen aus `core.multitabs`, die die `TabbedContainer`-Keys nicht nutzen
  (`Nb.ScrollPane.border`, unter FlatLaf null und von allen Scroll-Panes geteilt). Der nächste Vorfahr der
  Editor-Fenster mit `BorderLayout` (Tab-Zeile + Inhalt) bekommt die Karte; erneut bei jedem Öffnen/Aktivieren
  (`TopComponent.Registry`). Deinstallation setzt den vorigen Rahmen zurück. Das IDE-E2E prüft, dass er gefunden wird.
- [x] Sichtprüfung: das IDE-E2E speichert `screenshot-dark.png` und `screenshot-light.png` des Hauptfensters.

- [—] Java: `if`/`for`/`return` in `#C586C0` geht nicht: NetBeans meldet Steuerfluss-Keywords nicht als eigene
  Token-Kategorie (alle Keywords sind `keyword`). Bewusst nicht umgesetzt (nur mit eigenem Java-Lexer möglich).

## 2. Activity Bar + Seitenleiste (v2, wie VS Code)

### 2.1 Grundprinzip
- [x] **Eine Seitenleiste** (`SideBar`, eigene TopComponent in eigenem Mode `vscodeSideBar` links). Sie zeigt **Bereiche**
  (Explorer, Suche, Source Control, Services). Standard: **immer genau ein Bereich**. Ein anderer Bereich ersetzt ihn.
- [x] Option „Mehrere Bereiche gleichzeitig“ (aus = Standard): Die Bereiche stapeln sich als einklappbare Abschnitte.
- [x] Die NetBeans-Fenster Projects, Files, Favorites und Services werden beim Aktivieren geschlossen (gemerkt) und bei
  Deinstallation/Deaktivierung wieder geöffnet. Öffnet man eines später (Window → Projects, `Ctrl+1`), zeigt die
  Seitenleiste stattdessen den Bereich. Es gibt keine doppelte Ansicht und keinen alten Explorer-Bereich links.
- [x] Die Seitenleiste ist eine eigene Spalte ganz links (Mode `vscodeSideBar`, `permanent`, also leer unsichtbar).
  Vor dem Öffnen dockt sie sich selbst ein, weil bei Modulen, die in ein bestehendes Layout kommen, sonst
  der Editor-Bereich greift.
- [x] **Keine zweite NetBeans-Spalte links**: Fenster in den Modes `explorer` und `navigator`, auch von Fremd-Plugins
  wie „Opened Files“, wandern beim Start und beim späteren Öffnen als Tab in die Seitenleisten-Spalte.
  Debugging und Test Results (Activity-Icons) nehmen dort im Einzelmodus den Platz des Bereichs ein, wie Run & Debug in VS Code.
  Der Original-Mode wird gemerkt, und die Deinstallation stellt ihn wieder her.
- [~] Die Seitenleiste ist nicht minimierbar, nicht abdockbar und nicht maximierbar
  (`PROP_SLIDING_DISABLED`, `PROP_UNDOCKING_DISABLED`, `PROP_MAXIMIZATION_DISABLED`).
  Ohne Minimieren gibt es **kein „−“ und keinen Sliding-Streifen links**. Zumachen = Toggle aus (Klick aufs aktive Icon
  oder × am Tab).

### 2.2 Activity Bar
- [x] 48 px, SVG-Icons, eingefärbt je Zustand, Akzentlinie beim aktiven Element, Badge, Tooltip.
- [x] **Klick = Toggle**: Ist der Bereich sichtbar, Seitenleiste zu. Sonst Seitenleiste auf mit diesem Bereich
  (im Einzelmodus ersetzt er den vorigen).
- [—] ~~**Hover öffnet**~~: entfernt (Abschnitt 2l). Hover hebt das Icon nur hervor; nur beim Ziehen eines Abschnitts wirkt Verweilen auf einem Icon wie ein Klick.
  Ist die Option aus, öffnet nur ein Klick.
- [x] **Drag & Drop**: Icons per Maus verschieben. Die Reihenfolge wird gespeichert (Preferences).
- [x] **Einträge wählen**: Rechtsklick auf die Leiste, ein Haken je Eintrag, auch für eigene Bereiche und die anderer Plugins.
  Gilt für alle Fenster. Das Menü bleibt beim Klicken offen; wer den offenen Bereich ausblendet, schließt ihn.
  Befehle und Tastenkürzel öffnen ausgeblendete weiter. Options bleibt immer.
- [~] Badges: Source Control = Anzahl Änderungen, Explorer = ungespeicherte Dateien.

Elemente
| Icon | Bereich / Aktion | Typ |
|---|---|---|
| explorer | Explorer: Abschnitte Projects, Files, Favorites (einklappbar) | Bereich |
| search | Suche (Eingabe + Ergebnisbaum im Bereich) | Bereich |
| git | Source Control (Änderungen, Stage, Commit) | Bereich |
| services | Services (Datenbanken, Server, …) | Bereich |
| debug | Debugging-Fenster | NetBeans-Fenster (Toggle) |
| testing | Test Results | NetBeans-Fenster in der Seitenleiste |
| navigator | Navigator | eigener Bereich mit Abschnitt (2za) |
| plugins | Plugins (Installed, Updates, Available, Suche, lokale .nbm) | Bereich |
| settings (unten) | Options | Aktion |

### 2.3 Explorer-Bereich
- [x] Abschnitte mit Kopfzeile (Pfeil, Titel in Großbuchstaben), einklappbar wie in VS Code. Offene Abschnitte teilen sich die Höhe.
  Der Zustand wird gespeichert. Standard: Projects offen, Files und Favorites zu.
- [x] **Projects**: logische Sicht der offenen Projekte (`LogicalViewProvider`). Aktualisiert sich bei `OpenProjects`-Änderungen.
- [~] **Files**: physische Sicht der Projektordner (`DataObject.getNodeDelegate`).
- [~] **Favorites**: Inhalt von `config/Favorites` (wo NetBeans die Favoriten speichert). Gelesen über die Datei-API,
  weil die Favorites-API nur für Friends ist.
- [~] Auswahl setzt die `activatedNodes` der Seitenleiste. Damit funktionieren Kontextmenü, Run/Build und andere Aktionen
  wie im Original.

### 2.3b Abschnitte verschieben (wie VS Code Views)
- [x] Kopfzeile eines Abschnitts per Drag & Drop **hoch oder runter** im Bereich ziehen; blaue Einfügelinie zeigt die Stelle.
- [x] In einen **anderen Bereich** ziehen: über dem Icon in der Activity Bar kurz halten (600 ms) öffnet den Bereich,
  dann an die gewünschte Stelle fallen lassen. Fallen lassen direkt auf dem Icon (blauer Rahmen) hängt ihn dort ans Ende.
  Icons von NetBeans-Fenstern (Debugging, Test Results) nehmen keine Abschnitte auf: dort kein Rahmen.
- [x] **Zwischen zwei Icons**, vor das erste oder ans Ende (oberes oder unteres Sechstel eines Icons, blaue Einfügelinie; bei
  farbiger Leiste sind Rahmen und Linie in der Farbe der Icons): er wird dort
  ein eigener Bereich. Ist er schon allein in einem, wandert dessen Icon. Ein Abschnitt allein behält seine Kopfzeile, sonst
  gäbe es nichts zum Ziehen; einklappen lässt er sich dann nicht. Die Reihenfolge steht nach Schlüssel in `itemOrder` (früher
  nach Icon, das sich mehrere teilen können).
- [x] Rechtsklick (welche Icons) geht auf der ganzen Leiste, auch neben den Icons.
- [x] Verschiebbar: Projects, Files, Favorites, Services und Abschnitte anderer Plugins (`VSCodeLook/ExplorerSections`).
  Jeder hat einen Heimat-Bereich; die Anordnung steht je Bereich unter `sections.<view>`. Ein Abschnitt ohne Eintrag
  (neu oder neues Plugin) erscheint in seiner Heimat. Der Inhalt (Baum) wird beim Verschieben weiterverwendet.
- [x] Bereiche mit eigenem Inhalt (Suche, Source Control, Plugins) zeigen ihn als ersten, festen Abschnitt; verschobene
  Abschnitte folgen darunter.
- [x] Umsetzung ohne Hacks: Swing-DnD mit JVM-lokalem Flavor. Während des Ziehens liegt eine Drop-Ebene als Glass Pane
  über dem Hauptfenster (Bäume mit eigenem DnD schlucken den Drop sonst); danach kommt die vorige Glass Pane zurück.
- [x] Abschnitte in Source Control (Repositories, aktuelles Repository; Staged Changes, Changes) und Plugins (Updates,
  Installed, Available) lassen sich im Bereich hoch/runter ziehen (`Sections.localOrder`, gespeichert unter `order.*`,
  bleibt beim Neuaufbau). In andere Bereiche verschiebbar sind sie nicht: ihr Inhalt hängt am jeweiligen Bereich.

### 2.4 Suche-Bereich
- [x] Suchfeld, Schalter Groß/klein (Aa), ganzes Wort (ab), Regex (.*). Felder „files to include“ und „files to exclude“ (Globs).
- [x] Gesucht wird in den offenen Projekten (Source Groups). Ausgelassen werden Dateien, die `VisibilityQuery` ausblendet,
  nicht teilbare Dateien (`SharabilityQuery`, z. B. `target/`) und binäre oder große Dateien (> 2 MB).
  Die Suche läuft im Hintergrund, eine neue Eingabe bricht die alte ab.
- [~] Ergebnisbaum: Datei (Anzahl), darunter die Treffer-Zeilen. Klick öffnet die Datei an der Stelle.
- [x] Ersetzen wie VS Code: › neben dem Suchfeld blendet die Ersetzen-Zeile ein; „Replace All“ (`Ctrl+Alt+Enter`)
  mit Rückfrage, Kontextmenü „Replace All in File“. Wörtlich, mit Regex-Option `$1`-Gruppen. Offene Editoren werden
  im Dokument geändert (Undo, ungespeichert), andere Dateien mit ihrem Encoding geschrieben (`TextReplace`).

### 2.5 Source-Control-Bereich (Git über `org.netbeans.libs.git`)
- [x] Ein Repository pro Projekt-Wurzel. Kopfzeile mit dem aktuellen Branch.
- [~] Commit-Nachricht (einzeilig, wächst; Abschnitt 2l), Button **Commit** (`Ctrl+Enter`). Ist nichts gestaged, fragt ein Dialog, ob alle
  Änderungen committet werden sollen (wie VS Code „Smart Commit“).
- [x] Abschnitte **Staged Changes** und **Changes** mit Statusbuchstabe (M/A/D/U), farbig wie in VS Code.
  Pro Zeile: Stage (+), Unstage (−), Verwerfen (↶, mit Bestätigung, bei untracked Dateien löschen).
- [~] Klick auf eine Datei: Diff HEAD ↔ Arbeitskopie (`org.netbeans.api.diff`).
- [~] Aktualisieren bei Dateiänderungen (rekursiver Listener mit Debounce) und beim Fokussieren. Das Badge zeigt die Anzahl der Änderungen.

### 2.5b Plugins-Bereich (wie VS Code Extensions, über `org.netbeans.api.autoupdate`)
- [x] Liste aus `UpdateManager` mit `TYPE.KIT_MODULE`: ein Eintrag pro Plugin, auch Fremd-Plugins (wie VS Code pro Extension).
- [x] Suchfeld (filtert Name, Code-Name, Kategorie, Beschreibung). Buttons: Aktualisieren (lädt die Kataloge der Update Center neu)
  und „…“ mit **Install from File (.nbm)…** und **Open Plugins Dialog**.
- [x] Abschnitte **Installed** (n), **Updates** (n, nur wenn vorhanden) und **Available** (n), einklappbar.
  Pro Zeile: Name, Version, eine Zeile Beschreibung, rechts die Downloads (2zl), darunter die Aktionen: Install, Update oder
  Restart, bei installierten Disable/Enable und Delete als Icons (2zk). Rechtsklick zeigt dieselben Aktionen, ein Klick
  öffnet die Seite des Plugins (2zl).
- [~] Install und Update laufen über den Standard-Wizard von NetBeans (`PluginManager.openInstallWizard`: Lizenz,
  Download, Neustart). Enable, Disable und Delete laufen direkt über `OperationSupport`, mit Rückfrage und
  „Neustart nötig“, falls NetBeans ihn verlangt.
- [x] **Lokal installieren**: `.nbm`-Dateien wählen → `UpdateUnitProviderFactory.create(name, File...)` → Wizard.
- [~] Badge am Plugins-Icon zeigt die Anzahl der verfügbaren Updates.

### 2.5c Test Results als Panel
- [x] Test Results liegt wie Debugging in der Seitenleisten-Spalte (VS Code: Testing).
  Im Einzelmodus ersetzt es den Bereich. Der Original-Mode wird für die Deinstallation gemerkt.

### 2.6 Options (Tools → Options → Appearance → VS Code Look)
- [~] „Mehrere Bereiche gleichzeitig“ (aus), „Reihenfolge zurücksetzen“.

## 2b. Command Palette / Search Everywhere (ersetzt NetBeans Quick Search)

Ziel: alles in der IDE finden und ausführen, so schnell wie möglich. Bedienung wie VS Code (`Ctrl+P`, `Ctrl+Shift+P`)
und IntelliJ (`Shift Shift`). Eigene Implementierung, weil sich die Quick-Search-Provider von NetBeans nicht von außen
aufrufen lassen (die Konstruktoren von `SearchRequest`/`SearchResponse` sind package-private).

Öffnen
- [~] **Suchfeld mittig in der Titelleiste** (Komponente im `Menu`-Layer, füllt die freie Breite, Feld zentriert,
  Platzhalter = Hauptprojekt). Ein Klick öffnet die Palette im Modus „Alles“.
- [x] `Ctrl+P` Dateien, `Ctrl+Shift+P` Befehle (`>`), `Shift` `Shift` alles, `Ctrl+I` alles (statt Quick Search).
  Ein `KeyEventDispatcher` fängt die Tasten nur im Hauptfenster ab, also auch im Editor, wo `Ctrl+P` sonst
  Parameter-Hinweise öffnet. Jede Tastengruppe lässt sich in den Options abschalten.
- [~] Die NetBeans-Quick-Search in der Menüleiste wird per Layer ausgeblendet. Nach der Deinstallation ist sie wieder da.

Palette
- [x] Zentriertes Popup oben (wie VS Code), Eingabefeld + Ergebnisliste mit Abschnitten (Dateien, Befehle, Optionen, Symbole).
  Treffer sind hervorgehoben, rechts stehen Shortcut oder Pfad.
- [x] Präfixe: (keins) Dateien bzw. alles · `>` Befehle + Optionen · `#` Java-Typen und -Symbole · `:` Zeile im Editor ·
  `%` Textsuche (Such-Bereich der Seitenleiste) · `?` Hilfe zu den Präfixen.
- [x] **Mehrere Aktionen pro Treffer**: `Enter` = Standard. `→` oder `Ctrl+Enter` zeigt alle Aktionen des Treffers:
  - Datei: Öffnen, im Explorer zeigen, Pfad kopieren.
  - Befehl: Ausführen, Tastenkürzel zuweisen (Keymap), Namen kopieren.
  - Option: Öffnen, Pfad kopieren.
- [x] Leere Eingabe: bei Befehlen zuletzt benutzte Treffer, im Dateimodus die offenen und die zuletzt geschlossenen Dateien (2z).
- [x] `↑`/`↓`, `Enter`, `Esc` (zurück bzw. schließen), Klick. Fokusverlust schließt die Palette.

Schnell
- [~] Indexe im Hintergrund, nach „UI ready“ mit niedriger Priorität:
  - Dateien über `java.nio`: Source Groups der offenen Projekte, ohne `.git`/`node_modules`/`target`/`build` und
    nicht teilbare Ordner. Wird bei Datei- und Projektänderungen neu gebaut.
  - Befehle aus `Actions/**`, Name aus dem Layer-Attribut `displayName` ohne Instanzieren, Menüpfad aus `Menu/**`,
    Shortcut aus `Shortcuts` und `Keymaps`.
  - Optionen aus `OptionsDialog/**` (Name, Schlüsselwörter, Pfad für `OptionsDisplayer.open`).
- [x] Fuzzy-Matching wie VS Code: Teilfolge mit Bonus für Wortanfang, CamelCase, aufeinanderfolgende Zeichen und
  Dateinamen. Die Top-N laufen über einen begrenzten Heap. Jede Eingabe bricht die laufende Suche ab.
  Ziel: < 50 ms für 200.000 Dateien (`FuzzyTest.fastEnoughForBigProjects` prüft das).
- [~] Java-Symbole über `ClassIndex` (`getDeclaredTypes`/`getDeclaredSymbols`, Scope Source) und `ElementOpen`.

## 2c. Integriertes Terminal (pty4j + JediTerm)

Grundlage: **pty4j** (echte Pseudo-Terminals, unter Windows ConPTY/WinPTY) und **JediTerm** (Terminal-Widget von
JetBrains, xterm-Emulation, Farben, Maus, Scrollback). Das Terminal-Widget von NetBeans (`lib.terminalemulator`) ist
friend-only und deshalb nicht nutzbar. JNA kommt aus NetBeans (`org.netbeans.libs.jna`). pty4j und JediTerm
werden als `ext`-Jars im NBM mitgeliefert.

Shells (Profile, automatisch erkannt)
- [x] Windows: CMD (`cmd.exe`), Windows PowerShell (`powershell.exe`), PowerShell 7 (`pwsh.exe`),
  Git Bash, jede WSL-Distribution (`wsl -l -q`, Shell der Distribution), MSYS2/Cygwin-bash wenn vorhanden.
- [x] Linux/macOS: Shells aus `/etc/shells` und `$SHELL` (bash, zsh, fish, sh, …).
- [x] Remote: **SSH…** (Host abfragen, `ssh user@host` über den System-SSH-Client). Zuletzt benutzte Hosts
  erscheinen als eigene Profile.
- [x] Standard-Profil wählbar, Startordner = gewähltes Projekt bzw. Repository.

UI (wie VS Code)
- [x] Panel „Terminal“ unten (Output-Bereich). Oben rechts: **+** (neues Terminal mit dem Standard-Profil),
  **▾** (Profil wählen), **Split** (Terminal daneben), **Mülleimer** (beenden).
- [x] Rechts eine **Liste der Terminals** (bei mehr als einem), gruppiert nach Split-Gruppen. Klick wechselt,
  Doppelklick oder F2 **benennt um**, Rechtsklick: Umbenennen, Split, Beenden.
- [x] **Split**: zwei oder mehr Terminals nebeneinander in einer Gruppe (`JSplitPane`).
- [x] `Ctrl+\`` blendet das Panel ein und aus. In der Palette: „Terminal: Create New Terminal (Profil)“, „Terminal: Split“,
  „Terminal: Rename“, „Terminal: Kill“.
- [x] Theme-Farben aus FlatLaf (hell und dunkel), Schrift = Editor-Schrift. Kopieren und Einfügen über `Ctrl+Shift+C/V`,
  unter Windows Einfügen auch mit `Ctrl+V`. Rechtsklick fügt ein, mit Auswahl kopiert er sie; Shift+Rechtsklick öffnet das Menü.

Open in Terminal
- [x] Ein ausgeblendetes Panel lässt die Shells laufen (wie VS Code); IDE-Ende und Deinstallation beenden sie.
- [x] Source Control: Repository-Zeile → Rechtsklick „Open in Terminal“.
- [x] Explorer: Kontextmenü von Projekten und Ordnern → „Open in Terminal“, bei Dateien unter Tools: überall NetBeans'
  umgeleitete Action (`NetBeansTerminalAction`), in jedem Menü nur einmal.
- [x] Palette: bei Dateien und Ordnern die Aktion „Open in Terminal“ (Ordner der Datei).

## 2d. Source Control: Repository-Liste (wie VS Code)
Die Liste erscheint ab zwei Repositories (wie VS Code).
- [x] Oben der Abschnitt **Source Control Repositories**: ein Repository pro Zeile mit Name, Branch und Anzahl der
  Änderungen. Klick wählt das Repository, darunter stehen Commit-Feld, Staged Changes und Changes des gewählten.
- [x] Die Auswahl wird gespeichert. Rechtsklick auf ein Repository: Open in Terminal, Refresh.

## 2e. Umbau, Matisse, Seitenleiste, Options-UI (umgesetzt)

### 2e.1 Projektstruktur: Package by Feature, UI in Matisse
- [x] Pakete nach Feature: `activitybar`, `sidebar`, `sidebar.sections`, `explorer`, `search`, `scm`, `plugins`,
  `palette`, `palette.providers`, `terminal`, `theme`, `menu`, `titlebar`, `project`, `options`, `settings`, `contrib`,
  `common` (Farben `Colors`, Fenster `Windows`, Icons), `e2e`. `Installer` bleibt im Wurzelpaket (Manifest).
  Das Modul exportiert keine Pakete; `public` heißt nur „im Modul sichtbar“.
- [x] Große Klassen zerlegt: Palette-Provider je eine Datei (`FileProvider`, `CommandProvider`, …), `ActivityItem`/`ActivityTab`,
  `FileHit`/`LineHit`, `TerminalGroup`, Source Control in `ScmView` + `RepositoryList` + `ChangeList` + `ScmOpen`,
  E2E in `E2EScenario` (Ablauf) + `E2ESupport` + Schrittgruppen (`ThemeSteps`, `SideBarSteps`, `ViewSteps`,
  `PaletteSteps`, `TerminalSteps`, `LifecycleSteps`).
- [x] **Matisse-Formulare** (`.form` + `initComponents()`), im GUI-Builder bearbeitbar. Prinzip: das Formular ist das
  Gerüst (Aufbau, Texte, Platzhalter), die Logik füllt es nur noch (Daten, Farben aus dem Theme, Verhalten).
  - Ansichten: `ActivityBar` (Spalten oben/unten), `SearchView`, `PluginsView`, `TerminalView`, `PalettePanel`.
  - Bausteine: `Section` (Kopf + Inhalt, Kopf ist `SectionHeader`), `CommitBox`, `RepositoryPanel` (Commit-Feld + Listen).
  - Listenzeilen (Renderer): `PaletteRenderer` (Text, rechts Kürzel oder Schalter als Karten), `PluginCell`,
    (Source Control zeichnet seine Zeilen seit Runde 2s mit `StyledText`).
  - Dialoge/Seiten: `OpenProjectChoicePanel`, `SettingsPanel`, `SettingRow`.
- [x] Layer-Instanzen mit `instanceClass`, Ressourcen über absolute Pfade, Tests in die Feature-Pakete verschoben.
- [x] Activity Bar und Abschnitt sind jetzt Formulare (Gerüst); nur die selbst gezeichneten Teile bleiben Code:
  die Icons (`ActivityTab`: Icon, Badge, Aktiv-Strich), der Abschnittskopf (`SectionHeader`, als Komponente im
  Formular) und der Karten-Rahmen (`RoundedPanes`).

### 2e.2 Seitenleiste: X statt Minus
- [x] Das Minus der Tab-Zeile („Fenstergruppe minimieren“) blendet NetBeans nur global ein/aus (Branding-Schalter
  `Mode.Sliding.Enabled`, Systemeigenschaft für die Tab-Breite) – pro Bereich gibt es keine öffentliche Einstellung.
  Ohne Hacks: Minimieren schließt die Seitenleiste ganz (wie X und Activity Bar), kein schmaler Streifen mehr; ein
  minimierter Zustand aus einer früheren Sitzung wird aufgehoben. E2E: „minimizing the side bar closes it“.
- [—] Das Minus selbst bleibt sichtbar: nur global per Branding abschaltbar (`Mode.Sliding.Enabled`), was alle
  Fenster beträfe und für ein Plugin nur mit Hacks ginge.

### 2e.3 Neue Options-UI und settings.json
- [x] Tools › Options › Appearance › VS Code Look: jede Kategorie ist ein Knoten darunter im Baum der Optionen, mit ihren
  Einstellungen rechts (Titel, Beschreibung, Key). Gesucht wird mit der Suche des Fensters, geänderte Einstellungen mit farbigem Rand und ↺ zum
  Zurücksetzen, Ja/Nein als Kontrollkästchen, Auswahl als Liste, Text als Feld. Übernehmen erst mit Apply/OK.
- [x] Gespeichert in `config/VSCodeLook/settings.json`, nach Kategorien gegliedert (`sideBar`, `titleBar`,
  `keyboard`, `projects`, `terminal`), UI-Zustand (aufgeklappte Abschnitte, Reihenfolge, Layout) unter `state`.
  `JsonPreferences` ist eine `java.util.prefs`-Implementierung: bestehender Code und Listener bleiben gleich.
  Handänderungen an der Datei wirken sofort. Alte NbPreferences-Werte werden beim ersten Start übernommen.
  Lesen über das öffentliche `org.netbeans.libs.json_simple`. Deinstallation lässt settings.json stehen.
- [x] `SettingsRegistry`: jede Einstellung einmal beschrieben; daraus Baum, Seite, JSON-Gliederung und
  Palette-Schalter („Preferences: Side Bar: Several Views at Once“ …). Palette: „Open VS Code Look Settings (JSON)“.

### 2e.4 Command Palette
- [x] `Ctrl+Shift+P` setzt `> ` mit Cursor dahinter, nichts markiert (FlatLaf `selectAllOnFocusPolicy=never`).
- [x] Suchleiste in der Titelleiste: an der Fenstermitte ausgerichtet; E2E prüft sichtbar + mittig. Ursache des
  Verschwindens war das Burger-Menü (☰ hängte geteilte Layer-Instanzen aus der Titelleiste), behoben.

### 2e.5 Doppelte Rahmen
- [x] Keine Linie mehr rechts an der Activity Bar und unter der Tab-Zeile (`TabbedContainer.*.tabsBorder` leer);
  Inhaltsrahmen in Karten leer. Linien nur noch an den Kartenrändern.

### 2e.6 Titelleiste: Name in der Suchleiste
- [x] Die Titelleiste zeigt keinen Titel mehr (FlatLaf `JRootPane.titleBarShowTitle=false`); der Fenstertitel selbst
  bleibt NetBeans' eigener (Taskleiste, Alt+Tab). Die Suchleiste in der Mitte zeigt „Apache NetBeans IDE 31 – Search“,
  der Tooltip das offene Projekt. Deinstallation zeigt den Titel wieder.

## 2g. Runde: Theme-Reparatur, Start, Hover, Abschnitte, Optionen
- [x] **Theme kommt wieder**: Installiert gilt nur noch, wenn unsere `FlatLaf.properties` (Kennzeile
  „Installed by the "VS Code Look" plugin“) wirklich da ist. Hat NetBeans' FlatLaf-Dialog oder „Reset to FlatLaf …“
  sie ersetzt, spielt der nächste Start sie neu ein (vorher blieb die IDE im normalen FlatLaf, nur die Activity Bar
  dunkel). Palette: „Theme: Reinstall VS Code Look Theme“.
- [x] **Start ohne sichtbaren Umbau**: Aufbau in `WindowSystemListener.afterLoad` (nach dem Laden des Fensterlayouts,
  bevor das Hauptfenster erscheint); „UI ready“ holt nur Fehlendes nach. Jeder Schritt ist idempotent und wird
  gemessen (messages.log: „VS Code Look ready …“). Bremse gefunden und entfernt: das Einrahmen der Editoren erzeugte
  über `Mode.getTopComponents()` alle wiederhergestellten Editoren (4,7 s) – jetzt nur offene Fenster.
  Eingeklappte Abschnitte (Files, Favorites, …) bauen ihren Inhalt erst beim ersten Aufklappen (`LazyContent`).
- [x] **Menüs luftiger**: `MenuItem/Menu/CheckBoxMenuItem/RadioButtonMenuItem.margin = 6,12,6,12` (auch im ☰-Menü; bis 2m 7).
- [x] „Reset Open Project Choice“ ist kein Menüeintrag mehr (Einstellung „Projects › Open Project In“ mit ↺).
- [—] ~~Hover legt die Ansicht über den Editor~~ (`SideBarOverlay`): entfernt in Runde 2l.
- [x] **Alle Abschnitte ziehbar**, auch Source Control („Repositories“, „Changes“) und Plugins („Updates“,
  „Installed“, „Available“): ihre Controller füllen feste Panels, die Abschnitte gehören zur normalen
  Abschnittsverwaltung (Heimat Source Control/Plugins). Titel mit Zählern/Branch aktualisieren sich live.
- [x] **Neuer Options-Dialog für alle NetBeans-Optionen** (Tools › Options): links ein Baum aller Kategorien und
  Unterseiten (was NetBeans als Tabs zeigt, ist hier ein eigener Knoten), rechts die gewählte Seite mit Titel, Suche
  über Titel und Stichwörter. Kategorien/Seiten aus dem Layer `OptionsDialog` (`OptionsCategory`, `AdvancedOption`,
  öffentliche Options-SPI), Controller erst beim Anzeigen, gemeinsames Master-Lookup wie in NetBeans, OK/Apply/Cancel.
  „Classic Options…“ öffnet NetBeans' Dialog. Formular `OptionsDialogPanel`.
- [x] „Open in New Window“ in derselben Instanz: Projekt-Fenster (Abschnitt 3).

## 2h. Runde: Änderungsbaum, Terminal-Optik, Explorer
- [x] **Source Control**: „Staged Changes“ und „Changes“ sind die Oberknoten **eines** Baums im Commit-Bereich
  (`ChangeTree`), keine eigenen Abschnitte. Klick auf eine Datei zeigt den Diff; Kontextmenü je Datei (öffnen, Diff,
  stagen/unstagen, verwerfen) und je Gruppe (alle stagen/unstagen/verwerfen mit Rückfrage); Aufklappzustand gemerkt.
- [x] **Terminal**: Zeichen haben keinen eigenen Hintergrund mehr – Zellen, Terminalfläche und Widget nutzen dieselbe
  Farbe (Theme-Key `VSCodeLook.terminal.background/foreground`, sonst die Panelfarbe des LaF), also heller Text auf
  dunkel bzw. dunkler auf hell je nach Theme. Über dem Terminal der Text-Cursor (I-Beam). Werkzeugleiste mit
  18-px-SVG-Icons (`add`, `chevron-down`, `split`, `trash`) statt kleiner Zeichen.
- [x] **Explorer**: Projekte zeigen wieder das Versionslabel wie NetBeans' Projects-Fenster (Git: Branch, z. B.
  `[main]`) – `VcsNameNode` geht über den Dateisystem-Dekorator (`FileSystem.getDecorator().annotateNameHtml`) und
  zeichnet bei Statusänderungen neu. Der Abschnitt zeigt die Anzahl offener Projekte („Projects  2“).
- [x] **Projekt-Fenster** (Abschnitt 3) im echten IDE getestet; Ursache des ersten Fehlschlags: eine DOCTYPE-Zeile
  im Modus-XML, die NetBeans nicht auflöst (gespeicherte Modi haben keine).

## 2i. Größere Icons, Scrollbars wie NetBeans
- [x] Scrollbars: Breite, Rundungen und Abstände wieder FlatLaf-Standard (Theme v7); nur Farben bleiben VS-Code-artig.
  Gewünscht war größere Schrift und Icons, nicht dickere Scrollbars.
- [x] Haupt-Werkzeugleiste mit 24-px-Icons (NetBeans' eigene Einstellung `ToolbarPool.setPreferredIconSize`, alter
  Wert kommt beim Deinstallieren zurück).
- [x] Abschnitts-Chevrons und Such-Ersetzen-Umschalter als 16-px-SVG statt Textzeichen; Burger-Menü 20 px,
  Palette-, Terminal- und Repository-Icons 18 px, Lupe im Suchfeld als SVG, Options-Baum 20 px.

## 2j. Abschnitte, Änderungsbaum, Kopf-Aktionen
- [x] **Datei-Icons von NetBeans** überall, wo Dateien gelistet sind: Änderungen, Suchergebnisse, Palette
  (`FileIcons`: Knotenicon des DataObjects, je Endung gecacht; gelöschte Dateien über einen leeren Platzhalter in
  einem Speicher-Dateisystem). Ordner mit NetBeans' Ordnericon (offen/zu).
- [x] **Änderungsbaum verschachtelt**: Ordner als Knoten, Ketten einzelner Ordner zusammengefasst („a/b/c“, wie
  VS Code), Ordner zuerst, jeder Ordner zuklappbar (gemerkt), Kontextmenü auf Ordnern (stagen/unstagen/verwerfen).
  „View as List/Tree“ als Kopf-Aktion.
- [x] **Abschnitts-Layout** eigenes `StackLayout`: zugeklappte Abschnitte sind nur ihr Kopf, der letzte offene
  nimmt den Rest – kein Loch über den Köpfen mehr. **Größe ziehen**: die obere Kante jedes Kopfs (5 px, Cursor ↕)
  verschiebt Platz zwischen dem offenen Abschnitt darüber und dem darunter (Minimum 48 px, Größe pro Abschnitt
  gespeichert). Zwischen Abschnitten eine 1-px-Trennlinie.
- [x] **Caret** im Kopf: 18-px-SVG, auf die Großbuchstaben zentriert.
- [x] **Kopf-Aktionen** (VS Code „view title actions“): beim Überfahren eines offenen Abschnitts rechts Icon-Buttons
  und „…“ mit Menü. Projects: New Project, Open Project, Collapse All; „…“: Sort By (Name/Path/Open Order), Open
  Recent, Project Groups, Close All. Files: Collapse All, Sort By. Andere Explorer-/Services-Abschnitte: Collapse All.
  Repositories: Refresh; „…“: Sort By (Discovery Time/Name/Path), Clone. Changes: Commit, Refresh, View as
  List/Tree; „…“: **alle Git-Aktionen von NetBeans** für das gewählte Repository (Pull, Push, Clone, Checkout,
  Fetch; Untermenüs Commit, Changes, Pull/Push, Branch, Remote, Stash, Tags, History; Repository-Konfiguration,
  Git-Ausgabe) – NetBeans' eigene Aktionen aus `Actions/Git`, mit dem Repository-Ordner als Kontext.
  Plugins: Check for Updates / Refresh; „…“: Install from File, Plugin Manager.
- [x] **Burger-Menü**: der Abstand dahinter war NetBeans' `Menu/Spacer` (Glue vor der Schnellsuche), den FlatLaf's
  Menüleisten-Layout auch unsichtbar breit macht; im Burger-Modus per `Box.Filler.changeShape` auf 0, sonst Originalform.

## 2k. Runde: Scrollbars, Projekt-Fenster komplett, Aktionen, Menüs, Terminal, Suche
- [x] **Scrollbars wie FlatLaf**: keine Scrollbar-Einträge mehr im Theme außer der Breite. Ursache des „fetten“
  Aussehens: die Schrift 14 lässt FlatLaf die ganze UI um 1,25 skalieren (Breite 10 → 13 px); `ScrollBar.width = 8`
  ergibt wieder die originalen 10 px (E2E misst 10 px).
- [x] **Sort By Project Type** (Projects/Files): nach Projektart (Maven, Gradle, Ant, …), dann Name.
- [x] **Projekt-Fenster wie das Hauptfenster**: Editorbereich nur für Dateien (kein Projekt-Tab; ohne offene Datei
  ein VS-Code-artiger Leer-Hinweis `EmptyEditor`, der beim Öffnen einer Datei geht und nach der letzten wiederkommt),
  Statusleiste (Git-Branch, NetBeans-Statustext, Ln/Col des Editors im Fenster), **Panel-Fenster** unten angedockt
  (zweiter getrennter NetBeans-Bereich, wandert und skaliert mit; Entscheidung des Nutzers, da NetBeans je schwebendem
  Fenster nur einen Tab-Bereich kennt): Output, Notifications, Debugging, Test Results, Navigator usw. Schließen des
  Projekt-Fensters schließt das Panel, dessen Fenster gehen vorher an ihren Platz im Hauptfenster zurück.
- [x] **Projekt-Aktionen (Rename, Move, Copy) nie mehr deaktiviert**: Ursache war ein Timing-Problem – das
  Kontextmenü holte den Kontext vom umgebenden Fenster, dessen aktivierte Knoten erst nach dem (asynchronen)
  Fokuswechsel gesetzt wurden. Der Baum ist jetzt selbst der Kontext (`Lookup.Provider` über
  `ExplorerUtils.createLookup`, wie NetBeans' Projects-Fenster) und hat Copy/Cut/Paste/Delete in seiner ActionMap.
- [x] **Untermenüs, Rückweg**: `SubMenuReturn` hält Mausbewegungen im Elternmenü zurück, solange ein tieferes
  Untermenü offen ist und die Maus fährt (öffentliche `EventQueue.push`, wie FlatLaf's Sicherheits-Dreieck); gewählt
  wird erst das Element, auf dem die Maus ruht (90 ms, höchstens 400 ms).
- [x] **Terminal-Farben**: JediTerm nimmt für Zeichen `getDefaultStyle()` (Vorgabe schwarz auf weiß) – jetzt
  überschrieben mit den Theme-Farben.
- [x] **Suchergebnisse als Baum**: Projekt → Ordner (Ketten zusammengefasst) → Dateien mit NetBeans-Icons und
  Trefferzahl → Trefferzeilen mit Zeilennummer vorne.
- [x] **Abschnitt auf die Activity Bar ziehen** (freie Fläche zwischen/unter den Icons, Einfügelinie): er wird eine
  eigene Ansicht mit eigenem Icon – dem Icon der Gruppe, aus der er kam – und seinem Titel (`CustomViews`, in den
  Einstellungen gespeichert). Weitere Abschnitte lassen sich hineinziehen; verlässt der letzte die Ansicht, geht sie.
- [x] **Options-Baum**: Namen ohne Mnemonic-`&`. Grenze bis Runde 2m (dort gelöst): Stellen in NetBeans, die Optionen über die
  öffentliche API `OptionsDisplayer` öffnen (Links, „Configure…“-Buttons), öffnen den alten Dialog – die Klasse ist
  `final` und ohne Erweiterungspunkt.

## 2f. Bauprozess (GitHub Actions)
- [x] `.github/workflows/nbm.yml` in diesem Repo: bei jedem Push auf `main` (oder per Hand) JDK 17, NetBeans 31 als ZIP
  (Prüfsumme, nur `platform` und `ide`, mit Cache), `packageNbm`, GitHub-Release `v<Version>` mit der NBM und den Commits
  seit dem letzten Release. Keine Tests: sie laufen lokal.
- [x] `standalone/`: baut das Modul ohne die Sammlung (die liegt nicht auf GitHub). `build.gradle` dort ist der Teil der
  Sammlung, den die NBM braucht; Änderungen an deren NBM-Bau müssen auch hierher. Verglichen: 690 Dateien, gleicher Inhalt.
- [—] Das IDE-E2E läuft nicht in CI (startet NetBeans dreimal mit Userdir-Kopie, ~6 min, braucht Desktop): lokal mit
  `gradlew :vscode-look:e2e`.

## 2l. Runde: eigenes Repo, Titelleiste, Bäume, Commit-Feld, Demo-Bilder

- [x] Eigenes Git-Repo `netbeans-vscode-look` im Ordner `ide/vscode-look` (später Teil des Mono-Repos).
  Außerhalb des Moduls hängt nur `settings.gradle` (include) daran.
- [x] Titelleiste: nur das gezeichnete Suchfeld nimmt die Maus (`PaletteSearchBox.contains`); daneben bleibt
  Titelleiste (Fenster ziehen, Doppelklick). FlatLaf fragt `contains` nicht: das sagt ihm `JComponent.titleBarCaption`. Unit-Test `PaletteSearchBoxTest`.
- [x] Bäume flacher wie VS Code: `Tree.leftChildIndent = 4`, `Tree.rightChildIndent = 8` (12 statt 18 je Ebene,
  sichtbar 15 statt 22 px wegen der Schriftskalierung 1,25). Gilt für alle Bäume. Theme `VERSION = "10"`.
- [x] Commit-Nachricht (`CommitMessage`): einzeilig, wächst mit jeder Zeile (Enter oder Shift+Enter) bis 10 Zeilen,
  dann Scrollen. Platzhalter selbst gezeichnet (FlatLaf malt ihn nur für Textfelder). Nichtproportionale Schrift und
  eine Linie bei Spalte 72 (Git-Zeilenlänge); ohne Umbruch scrollt das Feld seitlich, die Linie kommt beim Tippen
  ins Bild. `Ctrl+Enter` committet. Unit-Test `CommitMessageTest`.
- [x] **Kein Hover-Öffnen mehr**: Option „Hover Opens Views“ und `SideBarOverlay` entfernt. Hover hebt ein
  Activity-Bar-Icon nur hervor. Nur beim Ziehen eines Abschnitts öffnet Verweilen (600 ms) auf einem Icon dessen
  Ansicht wie ein Klick, damit man ihn dort ablegen kann (`SectionDrag`). Unit-Test `hoverNeverOpensAView`.
- [x] Source Control: die Repository-Liste scrollt in ihrem Abschnitt (wie der Changes-Baum), auch wenn der
  Abschnitt kleiner gezogen ist.
- [x] README-Bilder: `gradlew :vscode-look:demo` startet NetBeans dreimal mit frischem Userdir (Theme-Installation,
  dunkel, hell) und einem Demo-Projekt (Kopie der Quellen als Maven-Projekt mit eigenem Git-Repo und Änderungen).
  `DemoScenario` malt die Fenster offscreen (die IDE darf hinter anderen Fenstern liegen) nach `docs/media`:
  PNGs und langsame GIFs (Bildfolge mit Haltezeiten). Ein Video (MP4) bräuchte einen Encoder wie ffmpeg; nicht
  eingebaut.

## 2m. Runde: Explorer wie NetBeans, getrennte Fenster, Options überall

- [x] **Menüs etwas enger**: `MenuItem/Menu/CheckBoxMenuItem/RadioButtonMenuItem.margin = 6,12,6,12`. Theme `VERSION = "11"`.
- [x] **Abschnitts-Labels mittig**: `SectionHeader.pad()` legt die Großbuchstaben genau in die Mitte zwischen Trennlinie
  und Unterkante (gleich viel Platz über und unter den Buchstaben, nicht über und unter der Textbox). Unit-Test misst
  das gemalte Bild.
- [x] **Hand-Cursor auf der Activity Bar**.
- [x] **Explorer wie NetBeans' Projects- und Files-Fenster** (`VcsNameNode`, gleiche Wege wie `BadgingNode` im Original):
  - Branch grau: `nb.versioning.textannotation.color` im Theme (`#8C8C8C` dunkel, `#717171` hell). NetBeans nimmt im
    dunklen Theme Weiß.
  - Incoming/Outgoing (`↓2 ↑1`) und Branch kommen vom Git-Decorator. Er bekommt jetzt wie im Original den Projektordner
    und die Dateien direkt darin; mit dem Ordner allein beschriftet Git nur die Wurzel des Repositorys, Module blieben leer.
  - Blaues Abzeichen und „Projekt defekt“ am Icon (`ImageDecorator`, `ProjectIconAnnotator`), Hauptprojekt fett.
  - Files: Projektname am Ordner, ausgeblendete Dateien (`.git`) fehlen, Module mit eigenem Projekt-Icon.
  - Rohes HTML im Namen: Der Git-Decorator maskiert den Namen, den er bekommt. Er bekommt deshalb wie im Original einen
    Platzhalter (der Fix aus 2l hatte die falsche Ursache und ist ersetzt).
  - E2E vergleicht Name und Icon-Pixel mit den echten NetBeans-Fenstern.
- [x] **Getrennte Fenster** (`ProjectScope`): Ein Projekt-Fenster kennt nur sein Projekt, das Hauptfenster alle Projekte
  ohne eigenes Fenster. Das gilt für Explorer, Suche, Source Control, Palette (Dateien, offene Editoren, Java, zuletzt
  benutzt), neue Terminals und die Zahlen an der Activity Bar. Schließt man ein Projekt-Fenster, kommt sein Projekt ins
  Hauptfenster zurück. „Dieses Fenster“ beim Öffnen ersetzt nur die Projekte dieses Fensters.
- [x] **Projekt-Fenster wie das Hauptfenster**: gleiche Ansichten und Abschnitte mit eigenem Inhalt (`ViewStack`, auch die
  Seitenleiste des Hauptfensters benutzt ihn), also gleichzeitig in beiden Fenstern. Dazu Kopf-Aktionen, Größen, Ziehen
  von Abschnitten, die sichtbaren Werkzeugleisten und Menüleisten-Knöpfe anderer Plugins, z. B. Run (`ProjectToolBar`),
  Seitenleiste als Karte mit X, Palette-Tasten und Strg+` auch im Panel-Fenster.
  Ein Fenster ohne offene Datei überlebt den Neustart.
  Grenzen: Eine Komponente kann nur in einem Fenster sein. Speicheranzeige, Konfigurations-Auswahl und die
  NetBeans-Statuszeile (Fortschritt) bleiben im Hauptfenster. Debugging, Navigator und Test Results öffnen im
  Panel-Fenster statt links.
- [x] **Options-Dialog überall** (`OptionsRedirect`): Links und Buttons öffnen ihn über `OptionsDisplayer`, der keinen
  Erweiterungspunkt hat, den Dialog aber über den Dienst `DialogDisplayer` zeigt. Ein eigener `DialogDisplayer` steht im
  Lookup davor, reicht alles weiter und tauscht nur den Options-Dialog aus. Die Zielseite bleibt erhalten: abgelesen am
  alten (nicht gezeigten) Panel. Erkannt wird es am Klassennamen; ändert NetBeans den, erscheint wieder der alte Dialog.
  „Classic Options…“ öffnet weiter den alten.

## 2n. Runde: Plugins immer links, Options-Seiten ohne Fehler

- [x] **Plugins öffnet immer die Ansicht links** (`PluginsRedirect`): Tools › Plugins und jeder andere Aufruf von NetBeans'
  Plugin-Manager zeigen die Plugins-Ansicht, im Fenster, in dem man gerade ist. Gleicher Weg wie bei den Optionen (eigener
  `DialogDisplayer`). „Plugin Manager...“ im Menü der Ansicht öffnet weiter den alten.
- [x] **NPEs auf Options-Seiten** (Makros, Code Completion, Hints, ...): Die Seiten verlassen sich auf die Reihenfolge von
  NetBeans' Dialog: `getComponent`, Listener, einhängen, dann `update()`. Unser Dialog rief `update()` zuerst auf, da gab
  es das Panel noch nicht. E2E öffnet jede Seite, speichert mit OK und meldet jede `RuntimeException`, auch nur geloggte.

## 2o. Runde: NetBeans' Fenster-Befehle auf unseren Abschnitten

- [x] **Strg+1, 2, 3, 5** (Window › Projects, Files, Favorites, Services) öffnen unseren Abschnitt (`explorer.Reveal`), im
  Fenster, in dem man gerade ist, auch wenn er in eine andere Ansicht gezogen wurde. Ein zugeklappter Abschnitt klappt
  auf und bekommt mindestens ein Drittel der Höhe; der Fokus steht im Baum. Der Layer tauscht nur die Implementierung der
  NetBeans-Aktionen aus: Menüs, Kontextmenüs und geänderte Tastenkürzel gehen mit. Öffnet anderer Code eines der alten
  Fenster, erscheint ebenfalls der passende Abschnitt (`NbWindows`).
- [x] **Select in Projects, Files, Favorites** (Strg+Shift+1, 2, 3, Editor- und Tab-Menü): wählt die Datei in unserem Baum.
  In der logischen Ansicht über `LogicalViewProvider.findPath`, sonst die Ordner hinunter. Gehört die Datei zu einem
  Projekt-Fenster, dann dort. Ist ihr Projekt nicht offen, fragt ein Dialog, ob es geöffnet werden soll.
- [x] **Rechtsklick auf die freie Fläche**: in Projects und Files das Menü von NetBeans' Projects-Fenster
  (`ProjectsTabActions`: New/Open Project, Recent, Groups, ...), in Favorites das von NetBeans' Favorites. „Collapse All“
  wirkt auf unseren Baum.
- [x] **Projekt hinzufügen**: „Open Project“ fragt jetzt This Window / Add to Workspace / New Window (auch als
  Einstellung). Hinzufügen gibt es nur im Hauptfenster; ein Projekt-Fenster gehört zu genau einem Projekt.
- [ ] „Synchronize Editor with Views“ wirkt nur auf NetBeans' eigene Fenster, nicht auf unsere Bäume.

## 2p. Runde: Helles Theme wie VS Code, Demo-Bilder

- [x] **Helles Theme folgt Light 2026**, dem hellen Standard-Theme der aktuellen VS-Code-Version (vorher Light Modern).
  Details in Abschnitt 1. Auch die Ersatzfarben im Code und die Editor-Farben (Auswahl, Links, Suche) sind angepasst.
- [x] **Gedrückte Knöpfe in Werkzeugleisten** („Source“ im Editor) sind grau statt blau, in beiden Modi.
- [x] **Demo-Bilder**: Der Editor hat in den dunklen Bildern das Profil „FlatLaf Dark“, in den hellen „FlatLaf Light“.
  `--laf` allein schaltet das Profil nicht um. Neu: Source Control und Optionen auch hell.
- [ ] Dunkles Theme bleibt Dark Modern; VS Codes neuer Standard ist Dark 2026.

## 2q. Runde: Branch, Favorites, Find, Update All

- [x] **Branch bei jedem Projekt in einem Git-Repository**: aus `HEAD` gelesen (`GitChanges.branchOf`), auch für Projekte in
  Unterordnern, verschachtelte Repositories, Worktrees und vor dem ersten Commit (NetBeans: `[0000000...]`). Ursache der
  Lücken: NetBeans' Cache für Versionslabels liefert nichts, bis Git die Dateien kennt, und wieder, sobald ein Eintrag
  abläuft. NetBeans' Label (mit `↑↓`) wird weiter gezeigt, wenn es da ist und zum Branch passt. Kein Branch, wenn das
  Repository das Projekt ignoriert.
- [x] **Favorites leer**: NetBeans' Fenster bekommt seine Favoriten erst nach dem Erzeugen; der Baum las sie einmal sofort.
  Er folgt jetzt der Wurzel (`NodeTree.follow`).
- [x] **Abschnitts-Titel mittig auch bei skalierter Anzeige**: `SectionHeader` rechnet in Bildschirm-Pixeln. Vorher bei
  150 % bis zu 2 Pixel zu hoch, der Pfeil bis zu 2 Pixel tiefer als der Text.
- [x] **Find...** im Menü von Projekten, Ordnern und Dateien: NetBeans gibt die Aktion nur eigenen Fenstern. Öffnet unsere
  Suche, eingegrenzt auf die Auswahl (`./projekt/ordner` in „files to include“, wie VS Codes Find in Folder).
  E2E vergleicht jeden Menüeintrag mit NetBeans' Projects-Fenster.
- [—] **Profile** bei Gradle-Projekten: in NetBeans selbst deaktiviert, der Profiler unterstützt dort kein Gradle. Bei Maven
  aktiv.
- [x] **Plugins**: Handzeiger über „Update“/„Install“; **Update All** aktualisiert alle in einem Assistenten. Plugins mit
  fehlenden Abhängigkeiten bleiben außen vor und werden genannt.
- [x] **Open Project fragt überall**: auch NetBeans' eigene Aktionen sind jetzt unsere (`OpenProject`, `RecentProjects`,
  „Open Project“ im Menü eines Ordners), nicht nur die Menü-Einträge. Vorher öffneten die Befehlspalette, angepasste
  Werkzeugleisten und das Ordner-Menü ohne Frage.
- [ ] Ohne Frage öffnen weiterhin: Recent Projects auf NetBeans' Startseite und das Plugin „Open Folder as Project“ (eigener Code).
- [x] **Optionen**: Cancel nach Apply rief `cancel()` auf gespeicherten Seiten auf (NPE in Formatting).
- Kein JavaFX: das Plugin ist reines Swing. NetBeans bietet JavaFX zum Installieren an, wenn eine Optionsseite einer noch
  nicht aktivierten Funktion geöffnet wird; der E2E-Test schließt diesen Assistenten.
- [ ] „Find...“ in Favorites außerhalb der offenen Projekte: deaktiviert, unsere Suche kennt nur Projekte.

## 2r. Runde: Projekt-Fenster mit eigenen Bereichen

- [x] **Ein Fenster, vier Bereiche** (`ProjectLayout`): links Activity Bar und Seitenleiste, Mitte Editoren, darunter ein
  Panel, ganz rechts ein zweites. NetBeans' schwebende Fenster haben nur einen Bereich; unten und rechts sind eigene
  Swing-Bereiche im selben Fenster. Drei Knöpfe neben dem Suchfeld blenden Seitenleiste, unten und rechts ein und aus.
  Tabs wandern per Ziehen oder Kontextmenü; Lage, Größe und Sichtbarkeit werden gespeichert (`projectLayout.*`).
- [x] **Eigenes Output, Terminal und Notifications je Fenster.** Output: `OutputRouter` steht als `IOContainer.Provider`
  vor NetBeans' Output und gibt jeden Ausgabe-Tab dem Fenster, in dem er benutzt wird; schließt das Projekt-Fenster,
  laufen seine Ausgaben im Hauptfenster weiter. Notifications: `NotificationLog` steht vor NetBeans'
  `NotificationDisplayer` und merkt sich alle seit dem Start. Terminal: `TerminalPanel` ist jetzt reines Swing, im
  Hauptfenster steckt es in `TerminalWindow`.
- [x] **Leerer Editor ohne Tab**: ohne offene Datei zeigt die Mitte dasselbe wie der leere Editor des Hauptfensters
  (`EditorBackground`): Logo, Aktionen (New Project…, Open Project…, New File…, Open File…, Go to File…, Show Dashboard)
  und ihre Tastenkürzel, ohne Rahmen. Bild und Aktionen kommen aus demselben Layer-Ordner `Windows2/Background`, aus dem
  NetBeans sie nimmt; was ein Plugin dort ergänzt, erscheint in beiden. Kein Tab mit dem Projektnamen.
- [x] **Notifications unten** bei Output und Terminal, wie im Hauptfenster. Rechts liegt von Haus aus nichts; der Bereich
  erscheint, sobald ein Tab dorthin wandert. Wer die Tabs schon verschoben hat, behält seine Lage.
- [x] **Das Fenster bleibt, wenn die letzte Datei schließt.** `createModeFromXml` ignoriert „permanent“ (NetBeans 31:
  `createMode(ModeConfig)` übergibt immer `false`), der leere Bereich wurde samt Fenster entfernt. Ein zugeordneter, nie
  geöffneter Platzhalter hält ihn.
- [~] Debugging, Test Results, Search Results, Navigator usw. gibt es in NetBeans nur einmal und nur in Bereichen seines
  Fenstersystems. Aus einem Projekt-Fenster öffnen sie weiter im angedockten zweiten Fenster darunter. (Ersetzt in 2t:
  kein zweites Fenster mehr, sie bleiben im Hauptfenster.)
- [x] **Sort By: Last Touched** (Projects/Files): zuletzt bearbeitetes Projekt zuerst. Es zählt die neueste Datei im Projekt
  (ohne `build`, `target`, `node_modules`, … und ohne Repositories darin), dazu ungespeicherte Änderungen. Bei
  Gleichstand das innere Projekt zuerst.
- [x] **Bäume noch 2 px flacher**: `Tree.rightChildIndent = 6` (13 statt 15 px je Ebene); der Pfeil bleibt, wo er ist.

## 2s. Runde: Geschwindigkeit

Gemessen mit `VSCODELOOK_PERF="<Ordner;…>" gradlew :vscode-look:e2e -Pe2eOnly=perf` (`PerfSteps`; Zeiten in `perf.txt`,
Profil in `perf.jfr`). 19 Projekte; beim ersten Lauf war der Rechner etwa halb so schnell (NetBeans' eigener Baum 5,2 statt
2,1 ms), der Rest ist Gewinn.

| Vorgang | vorher | jetzt |
|---|---|---|
| Seitenansicht wechseln | 64 ms (max. 339) | 8 ms (max. 16) |
| Einstellung speichern (jeder Schritt beim Ziehen) | 31 ms | 0,07 ms |
| Source Control zeichnen | 28 ms | 7 ms |
| Plugins zeichnen | 24 ms | 6 ms |
| Suchergebnisse zeichnen | 11 ms | 2 ms |
| Activity Bar zeichnen | 3,4 ms | 0,3 ms |
| Projektbaum zeichnen (NetBeans im selben Lauf) | 6,8 ms (5,2) | 2,4 ms (2,1) |
| Suche in allen Projekten | nach 30 s nicht fertig, Hänger bis 169 ms | 5 s, höchstens 17 ms |
| 600 Build-Dateien, Rechenzeit aller Threads | 105 s | 1,6 s |

- [x] **Zeilen ohne HTML** (`StyledText`): farbige und fette Teile direkt gezeichnet, mit der Schriftglättung des Systems.
  Listen und Bäume haben feste Zeilenhöhen, nichts wird mehr einzeln vermessen.
- [x] **Suche**: Dateien parallel gelesen, generierte Ordner übersprungen, Treffer in Scheiben von 8 ms angezeigt.
- [x] **Einstellungen** gebündelt im Hintergrund geschrieben (400 ms), beim Beenden sofort.
- [x] **Source Control** liest nur das geänderte Repository, hört nicht auf `build`, `target`, `node_modules`, … und baut die
  Ansicht nur bei echten Änderungen neu. **Behoben:** Der angefangene Commit-Text ging bei jeder Dateiänderung verloren.
- [x] **Icons** je Größe und Farbe einmal gerendert; offene Fenster gemerkt statt bei jedem Zeichnen abgefragt.
- [x] **Projektknoten** melden ein neues Label nur, wenn es anders ist, und geben geänderte Projekt-Badges weiter.
- [ ] Dateien öffnen (bis 0,5 s) und Editor-Tabs wechseln (bis 80 ms) blockieren noch; im Profil ist das NetBeans' Fenstersystem.

## 2t. Runde: Eigenständige Fenster, neues leeres Fenster

Ziel (Nutzer): Ein weiteres Fenster arbeitet wie das Hauptfenster, autark, ohne etwas vom Hauptfenster zu benutzen.
Entscheidung des Nutzers: erst alles mit öffentlichen APIs; gepatchte Kernmodule nur, wenn das nicht reicht.

- [x] **Kein Panel-Fenster mehr.** Das zweite, unten angedockte Fenster gehörte dem Hauptfenster (NetBeans macht schwebende
  View-Bereiche zu Dialogen des Hauptfensters). Es ist weg; Fenster aus alten Sitzungen gehen beim Start ins Hauptfenster zurück.
- [x] **Nichts wandert herüber.** NetBeans' Fenster, die es nur einmal gibt (Test Results, Navigator, Search Results, …),
  bleiben im Hauptfenster; die Activity Bar eines Projekt-Fensters bietet sie nicht an. Window › Output im Projekt-Fenster
  zeigt dessen eigenes Output; NetBeans' Output öffnet dafür nicht im Hauptfenster.
- [x] **Run and Debug** (`DebugView`): eigene Ansicht mit Variables, Watch, Call Stack, Breakpoints, Threads, Sessions als
  verschiebbare Abschnitte, je Fenster eigene Komponenten über die öffentliche `ViewFactory` des Debuggers. Im
  Projekt-Fenster statt NetBeans' Debugging-Fenster.
- [x] **Eigene Menüs** (`LayerMenus`): das Burger-Menü eines Projekt-Fensters baut NetBeans' Menüs neu aus dem Layer
  (`Menu/`), mit Tastenkürzeln der Keymap; nichts wird aus der Menüleiste des Hauptfensters geliehen.
- [x] **Eigene Toolbar-Teile**: Konfigurations-Auswahl für das Projekt des Fensters (`ConfigBox`,
  `ProjectConfigurationProvider`) und Speicheranzeige (`MemoryMeter`).
- [x] **Statusleiste**: laufende Aufgabe mit Fortschritt (`ProgressLine`, öffentliche Progress-SPI), Branch des Projekts.
- [x] **Fenster mit beliebig vielen Projekten**: Ein Fenster hält null bis n Projekte (`projectWindows.<mode>` = Ordner,
  durch `;` getrennt). „Dieses Fenster“, „Hinzufügen“ und „Neues Fenster“ gelten in jedem Fenster. Ein Projekt, das im
  Fenster geschlossen wird, verlässt es; das Fenster bleibt (wie VS Codes Close Folder). Schließt man das Fenster, kommen
  seine Projekte ins Hauptfenster.
- [x] **File › New Window, Strg+Umschalt+Alt+N** (`NewWindowAction`): neues Fenster ohne Projekte mit dem leeren Editor des
  Hauptfensters (die eigene Startseite mit den zuletzt geöffneten Projekten entfiel dafür; sie stehen in File › Open Recent
  Project). Ein Projekt, das man von dort öffnet, öffnet ohne Rückfrage in diesem Fenster.
- [x] **Was NetBeans selbst öffnet, bleibt im Fenster**: ein Projekt aus dem New-Project-Assistenten, benötigte Projekte usw.
  kommen in das Projekt-Fenster, aus dem heraus sie geöffnet wurden.
- [x] **Eigene Liste zuletzt geöffneter Projekte** (`RecentList`, settings.json `recentProjects`, höchstens 20) für Open
  Recent Project. **Behoben:** NetBeans' `RecentProjects` ist nur für Friend-Module von `projectui`
  freigegeben; Open Recent Project fand die Klasse zur Laufzeit nicht.
- [x] **Bäume flacher**: `Tree.leftChildIndent = 2` (10 statt 13 px je Ebene). `rightChildIndent` (Pfeilmitte bis Icon)
  bleibt 6, sonst läge der Pfeil auf dem Icon. Theme `VERSION = "14"`.
- [x] **Suche**: ein aufgeklappter Ordner bleibt, wo er ist (`setScrollsOnExpand(false)`), statt nach oben zu rücken.
- [x] **Menüleiste 1:1 wie im Hauptfenster**: die Einträge von `Menu/` in derselben Reihenfolge, je Fenster neu
  gebaut (Burger, Menüs, Suchfeld, Knöpfe anderer Plugins), mit derselben Einstellung für das kompakte Menü; ändert man
  sie, folgt das Fenster. E2E vergleicht Menünamen und die Einträge von File mit dem Hauptfenster.
- [x] **Fenster aus dem Projekt-Fenster docken dort an** (z. B. GitLogBeans): Ein NetBeans-Fenster mit Öffnen-Aktion
  (`TopComponent.openAction`, Layer-Attribut `component` als `newvalue`) bekommt je Projekt-Fenster eine eigene Instanz
  mit der ID „preferredID@Fenster“ (Menü, Palette, Tastenkürzel); NetBeans' Instanz bleibt im Hauptfenster. Fenster, die
  ein Plugin für den Anlass neu macht (Diff, Log, …), docken im Projekt-Fenster an. Fenster, die es nur einmal gibt
  (Fabrikmethode statt `newvalue`), bleiben im Hauptfenster.
- [x] **Notifications wie im Hauptfenster** (`NotificationsView`): Tabelle mit Priority, Message, Date Created, Category
  (ungelesen fett, neueste oben), Details rechts, Quick Filter und Kategorie-Filter links, NetBeans' Kontextmenü.
  `MenuToggleButton` aus Apache NetBeans übernommen (Apache License 2.0).
- [x] **Ctrl+Shift+P zeigte manchmal keine Kommandos.** Ursache: Die Palette suchte nacheinander auf einem Thread; eine
  Suche, die nicht abbricht (Java-Index während NetBeans scannt, aus Shift Shift oder Ctrl+I), hielt die Kommandos auf.
  Suchen laufen jetzt nebeneinander, die nächste unterbricht die letzte (`PaletteQueueTest`).
- [x] **„Add to Workspace“** statt „Add to This Window“.
- [x] **Options-Suche springt zum Treffer**: zeigt die erste Seite, die selbst passt (nicht nur ihre Kategorie), öffnet
  dort den Tab mit dem Treffer, scrollt hin und markiert alle Beschriftungen, Checkboxen, Buttons und Rahmentitel mit
  allen Suchwörtern (`PageMarks`, ein `JLayer` über der Seite). Suche startet nach 250 ms Tipp-Pause.
- [x] **Behoben: IDE fror beim Öffnen von Dokumenten ein** (bis 43 s, z. B. Markdown, Editor leer): Das Fenster eines
  Dokuments wurde über NetBeans' Projekt-Abfrage auf dem EDT bestimmt, die wartet, solange Projekte laden. Jetzt nur über
  die Pfade der Projektordner. E2E nimmt EDT-Proben beim Öffnen und schlägt fehl, wenn unser Code den EDT hält.
  Die joni-Exception bei Markdown kommt aus der Grammatik von TextMate Languages (`(?<=_\1)`: Rückverweis im
  Lookbehind, kann joni nicht) und ist davon unabhängig.
- [x] **Notifications mit Bauteilen als Details** (z. B. „Show Details“ und der Exception-Text bei Unexpected Exception):
  jedes Projekt-Fenster zeigt eine Kopie (`DetailsCopy`), deren Knöpfe die Originale auslösen. Im schmalen Panel
  (unter 600 px) stehen die Details unter der Tabelle, und sie hat nur Message und Date Created.
- [x] **Tabs und Bereiche wie im Hauptfenster**: X am aktiven Tab; geschlossene Tabs kommen über Window › Output, Strg+` oder
  den Bereichs-Knopf in der Titelleiste zurück, Shells und Ausgaben laufen weiter. Der Strich minimiert einen Bereich in
  die Leiste unten; ein Klick dort holt ihn mit diesem Tab zurück. Beides übersteht den Neustart.
- [x] **Behoben:** Ein fürs Hauptfenster geöffnetes Projekt landete im Projekt-Fenster, wenn das beim Fertigladen aktiv war.
- [ ] **Grenzen ohne Kernmodule** (NetBeans' `core.windows`, `gsf.testrunner.ui`, Navigator):
  - Minimiert man das Hauptfenster, blendet NetBeans alle schwebenden Fenster aus (`ViewHierarchy.changeStateOfSeparateViews`),
    also auch Projekt-Fenster.
  - Schließen des Hauptfensters beendet NetBeans samt aller Fenster.
  - Test Results und Navigator gibt es nur im Hauptfenster: die Test-Runner-UI ist nur für Friend-Module öffentlich, und
    Navigator-Panels wie das von Java sind Singletons.

## 2u. Runde: Viele Repositories, Anzeige-Modi, Editor-Outline, alles einstellbar

- [x] **Behoben: keine Repositories in Source Control.** Ein Thread las alle Repositories nacheinander mit NetBeans'
  Git-Bibliothek (über 9 Minuten je großem Checkout) und hörte auf jeden Ordner. Jetzt stehen alle sofort in der Liste
  („Reading the changes…“), das installierte `git` liest den Status, vier Repositories gleichzeitig; gemessen: elf
  Repositories in 13,8 s. Ohne `git` oder mit ausgeschalteter Option liest weiter die Bibliothek.
- [x] **Repository-Zeilen wie VS Code** (`RepositoryRow`): Icon (Haken: ausgewählt), Name, Branch mit `*` (geändert) oder `+`
  (gestaged), Sync mit `0↓ 10↑` oder Veröffentlichen, Pull-Request-Seite, `…`-Menü.
- [x] **Terminal-Name** „Projekt (Shell)“. Der Teil in Klammern folgt der Shell, auch wenn im Terminal eine andere startet.
- [x] **Umschalter links, unten, rechts, nur Editor** in der Titelleiste jedes Fensters (`LayoutButtons`), auch unter View ›
  Appearance. Im Hauptfenster werden unten und rechts minimiert: die Namen bleiben am Rand stehen, wie bei NetBeans.
- [x] **Anzeige-Modi wie IntelliJ** (`viewmode`), View › Appearance oder Rechtsklick auf den Nur-Editor-Knopf:

  | IntelliJ | NetBeans 31 | hier |
  | --- | --- | --- |
  | Full Screen | Full Screen (Alt+Umschalt+Enter), nur Hauptfenster | NetBeans' Modus, dazu Projekt-Fenster |
  | Distraction-free | Show Only Editor (Strg+Umschalt+Enter), nicht zentriert, nur Hauptfenster | neu: zentrierter Text |
  | Presentation | – | neu: Vollbild, nur Editor, große Schrift |
  | Zen | – | neu: Distraction-free im Vollbild |
  | Compact | – | neu: Option |

  Nur Editor bleibt als eigener Modus. Beim Beenden kommt zurück, was vorher offen war. Die Editor-Tabs bleiben im
  Projekt-Fenster sichtbar; im Hauptfenster blendet NetBeans sie aus.
- [x] **Compact Mode** (`CompactMode`): Zeilen, Toolbar-Icons und Activity Bar sofort, Tabs, Menüs und Felder ab dem nächsten
  Start. Nicht alles sofort, weil `updateComponentTreeUI` NetBeans' Editoren Zeilennummern und Rahmen nimmt.
- [x] **Editor-Outline** (`outline`): die Datei klein in Syntaxfarben rechts in jedem Editor, sichtbarer Teil markiert, Klick
  und Ziehen scrollen. Farben und Vorschau: siehe 2w. Grenze: 30.000 Zeilen, 160 Spalten.
- [x] **Alles einstellbar** (Options und settings.json): neue Kategorien Explorer, Source Control, View, Editor Outline. Neu:
  Activity Bar, Layout Buttons, Large Tool Bar Icons, Keep Submenus Open, Rounded Panes (nächster Start), Compact Mode,
  Textbreite und Schriftgröße der Modi, Outline (an, Vorschau, Farben, Breite), Sortierung von Projekten und Repositories,
  Changes as Tree, Installed Git, Shell in the Name.

## 2v. Runde: Symbole im Baum, zusammengehörige Dateien, Git-Graph, freie Icons, Hell/Dunkel, Zoom

- [x] **Dateien im Explorer klappen auf** (`structure`): Klassen, Methoden, Felder, Schlüssel, Überschriften … mit Parametern und
  Typ, in Projects, Files und Favorites. Doppelklick springt hin; nach dem Speichern wird neu gelesen. Gelesen wird erst
  beim Aufklappen, Dateien über 2 MB nicht.
  - Vorgabe des Nutzers: sprachunabhängig, Tree-sitter statt Reflection oder Kernmodule, JDK 17, keine Bindung eines
    einzelnen Entwicklers. Daher `io.github.tree-sitter:ktreesitter-jvm` (offiziell, MIT, Java-17-Bytecode). Das offizielle
    `jtreesitter` braucht JDK 22, `tree-sitter-ng` stammt von einem Einzelnen.
  - 29 Grammatiken aus den Organisationen `tree-sitter` und `tree-sitter-grammars`, Commits und Lizenzen in
    `grammars/grammars.txt`, gebaut mit `grammars/build.py`. HTML, Vue und Svelte zeigen auch Skript und Style darin.
  - Je Sprache nur eine Abfrage (`structure/queries/<sprache>.scm`); der Java-Code kennt keine Sprache.
  - Andere Dateitypen: NetBeans' **öffentliche** Schnittstelle `org.netbeans.spi.lsp.StructureProvider`, die u. a. PHP, JS,
    CSS, YAML, Go, Twig, Groovy und ANTLR anbieten. Sie ist nicht auf Friend-Module beschränkt.
  - **Wichtig:** JNA entlädt eine Bibliothek, die niemand festhält; die Sprache liegt aber in deren Speicher. `Grammar` hält sie
    fest, sonst stürzt die JVM nach der nächsten Garbage Collection ab (Test `grammarsSurviveGarbageCollection`).
  - Belastung: rund 9.900 echte Dateien parallel ohne Absturz, meist 1 bis 8 ms je Datei (`STRUCTURE_FILES`).
- [ ] Bibliotheken für Linux und macOS: `build.py` kann sie bauen, es gibt sie noch nicht. Dort greift die NetBeans-Schnittstelle.
- [x] **Zusammengehörige Dateien ineinander** (`FileNesting`, wie VS Codes File Nesting): `package-lock.json` in `package.json`,
  CSS in SCSS/Sass/Less/Stylus, Map in CSS, JS und Tests in TypeScript, Angular-Teile in der Komponente, Lockfiles von
  Composer, Cargo, Go, Python, Ruby, `mvnw` in `pom.xml`, `gradlew` in `build.gradle`, `.env.*` in `.env` und mehr. Die Regeln
  stehen als Text in den Optionen. Select in Projects/Files findet auch verschachtelte Dateien.
- [x] **Graph in Source Control** (`GitGraph`, `GraphView`): Commits mit Spuren für Abzweigungen und Merges, Marken für lokale und
  entfernte Branches und Tags, Zeilen „Outgoing/Incoming Changes“. Klick zeigt die Dateien eines Commits, Doppelklick deren
  Änderung. Kopf: aktueller Commit, Fetch, Pull, Push, Refresh; Auto oder alle Branches. Braucht das installierte `git`.
- [x] **Behoben:** `git init` in einem offenen Projekt wurde nicht bemerkt.
- [x] **Freie Icons**: alle Icons sind jetzt Googles Material Symbols (Apache License 2.0, `icons/LICENSE.txt`).
- [x] **Hell/Dunkel ohne Neustart** (`ThemeSwitch`): Knopf in der Titelleiste, View › Appearance. NetBeans hört auf
  `UIManager.setLookAndFeel` und tauscht seine Werte selbst. `LookRefresh` frischt alle Fenster auf, lässt aber den Editoren ihr
  UI (sonst fehlen Zeilennummern) und Bäumen ihren Zustand. Die Editor-Farben wechseln über die Optionsseite Fonts & Colors.
- [x] **Zoom für die ganze IDE** (`Zoom`, 70 bis 200 %): Alt+Umschalt mit +, -, 0, View › Appearance oder Option. Schrift des
  Look and Feel (FlatLaf leitet Zeilen und Abstände daraus ab), eigene Leisten und Icons, Terminals, Editoren. NetBeans' eigene
  16-px-Icons sind Bilder fester Größe und wachsen nicht mit.
- [x] **Behoben:** Java-Typen fehlten in der Palette (`LinkageError`): die Abhängigkeit auf `org.netbeans.libs.javacapi` fehlte.

## 2w. Runde: Farben der Outline, Themenwechsel mit Fortschritt, Pull Request nur wo er passt

- [x] **Behoben: blaue Knöpfe im hellen Theme.** „Commit“ und „Update All“ hatten nur Grundfarbe und weiße Schrift; unter der Maus,
  gedrückt und mit Fokus kam der graue Knopf durch. Jetzt gibt es einen Stil für alle Zustände (`Colors.ACCENT_BUTTON`). Auch
  Standardknöpfe in Dialogen waren mit Fokus fast weiß (`Button.default.focusedBackground`).
- [x] **Behoben: Graph blieb nach dem Wechsel hell.** Was beim Wechsel nicht im Fenster hängt, wird nicht aufgefrischt. Hinweis und
  Liste des Graphen hängen jetzt beide darin (`CardLayout`).
- [x] **Outline in genau den Farben des Editors** (`TextColors`): Es gibt keine öffentliche Schnittstelle für die fertigen Farben
  (Lexer, semantische Farben, TextMate, andere Plugins). Der Editor malt sich deshalb in eine eigene `Graphics2D`, die nichts
  zeichnet und nur Ort und Farbe jedes Textstücks notiert. In Scheiben von 8 ms, damit nichts wartet. Text in zugeklappten
  Faltungen behält die Farben des Lexers. Semantische Farben kommen später; einmal je Sekunde wird der sichtbare Teil verglichen.
- [x] **Ruhige Vorschau statt Fisheye** (Wunsch des Nutzers): neben der Maus zeigt ein Kasten fester Größe den Ausschnitt, vom Editor
  selbst gemalt. Option `outline.preview`.
- [x] **Themenwechsel mit Fortschritt, ohne Sperre:** 2 bis 5 s der Wartezeit waren das Farbprofil; NetBeans schreibt dabei jede Art
  von Editor-Markierung als eigene Datei. Das läuft jetzt im Hintergrund, wie in NetBeans' eigenem Optionen-Dialog, als eine
  gebündelte Dateiänderung und mit Fortschritt in der Statusleiste. Danach wechselt alles auf einmal.
- [x] **Pull Request nur, wo einer möglich ist** (`PullRequest`): vorher bei jedem Repository mit GitHub-Remote, auch auf `main`.
  Jetzt: ein Branch, der von einem anderen abzweigt und eigene Commits hat. Nie für `main`, `master`, `trunk` und den
  Standard-Branch, nicht ohne eigene Commits, nicht wenn schon gemergt. Ziel ist der nächstliegende Branch (z. B. `develop`
  statt `main`), bei einem Fork das Original. Ist der Branch nicht veröffentlicht, fragt ein Klick, ob er gepusht werden soll.
  Grenze: Ob es schon einen Pull Request gibt oder per Squash gemergt wurde, ist ohne Anmeldung bei GitHub nicht zu sehen.

## 2x. Runde: Fokusmodus, Commit der Zeile

- [x] **Fokusmodus** (`FocusMode`, wie JetBrains' „Focus Mode 2“, MIT): der Teil am Cursor (Klasse, Methode, Block) behält seine
  Farben, alles andere steht in einer gedämpften Farbe. Der Teil ist die innerste Faltung am Cursor, die kein Kommentar und
  nicht die Imports ist; damit geht es für jede Sprache, die NetBeans faltet (öffentliche Fold-API). Eine Highlights-Ebene für
  alle Editoren (`Editors/` im Layer). View › Appearance › Focus Mode, Optionen „Focus Mode“ (aus) und „Focus Mode Color“
  (leer: aus Text- und Hintergrundfarbe). Zeilenumbrüche bleiben ungefärbt, sonst zeigt NetBeans dort ein Zeichen.
  Grenze: Ohne Faltungen (manche Sprachen) wird nichts gedämpft; Javadoc über einer Methode gehört nicht zu ihr.
- [x] **Commit der Zeile** (`LineBlame`, wie VS Code): hinter der Zeile des Cursors „Autor, vor 2 Tagen • Nachricht“, eigene als
  „You“, Ungespeichertes als „You • Uncommitted changes“. `git blame --porcelain --contents -` mit dem Text des Editors, also auch
  für geänderte Zeilen richtig; Zeilenenden wie in der Datei. Angezeigt als NetBeans' eingeblendeter Text (Attribut
  `virtual-text-prepend`, das auch Javas Parameternamen nutzen) vor dem Zeilenumbruch. Option „Commit of the Line“ (an). Grau und
  in der Hinweisschrift: so malt NetBeans eingeblendeten Text. Braucht das installierte `git`.

## 2y. Runde: Hell/Dunkel lesbar überall (WCAG AA)

- [x] **Behoben: GUI-Builder und seine Hinweisleiste blieben im alten Theme** (dunkle Schrift auf dunklem Grund, 1,09:1). NetBeans
  kopiert manche Theme-Farben in eigene Farben; `LookRefresh` erkennt sie jetzt auch am Wert (`BACKGROUNDS_BEFORE`,
  `TEXTS_BEFORE`, eine Rangfolge für Werte, die mehrere Schlüssel haben) und gibt ihnen die Farbe des neuen Themes.
- [x] **Prüfung im IDE-E2E** (`ContrastSteps`): mit GUI-Builder, Palette, Properties und Navigator offen, beim Start dunkel, nach
  dem Wechsel hell und wieder dunkel: jeder Text (Labels, Knöpfe, Felder, Zellen von Listen, Bäumen, Tabellen) gegen das, was
  dahinter liegt, mindestens 4,5:1 (große Schrift 3:1, abgeschaltete Bedienelemente ausgenommen, wie WCAG); kein Fenster zu mehr
  als einem Drittel in den Farben des anderen Themes. Bericht `contrast.txt`.
- Grenze: geprüft wird, was dabei offen ist; Inhalte, die eine Komponente selbst malt, nur über das Fensterbild.

## 2z. Runde: Benachrichtigungen als Toasts, Sprache einer offenen Datei

- [x] **Toasts** (`Toasts`, wie VS Code): neue Benachrichtigungen unten rechts im aktiven Fenster, über seiner Statusleiste,
  höchstens drei; die neueste unten, eine vierte schiebt die älteste weg. Sie bleiben, bis man sie schließt (X). Schweregrad
  als Symbol (Fehler, Warnung, sonst das Symbol der Benachrichtigung oder Info). Hat sie eine Aktion, ist ihr Text ein Link
  (führt sie aus und schließt den Toast, wie NetBeans' Ballon). Lange Texte (über 180 Zeichen) und Benachrichtigungen mit
  eigenem Detail-Panel bekommen „Show Details“: öffnet die Notifications des Fensters, im Projektfenster unsere mit der
  Benachrichtigung ausgewählt, im Hauptfenster NetBeans' eigene (dort ohne Auswahl: keine öffentliche API). Alle bleiben in
  den Notifications; NetBeans bekommt sie still (`Priority.SILENT`), damit sein Ballon nicht zusätzlich erscheint, und zeigt
  dort deshalb die stille Priorität. Option „Notifications as Toasts“ (an); aus: NetBeans' Ballon wie vorher.
- [x] **Sprache einer offenen Datei** (`LanguageMode`, `LanguagePicker`, wie VS Codes „Change Language Mode“): in der
  Statusleiste die Sprache des Editors (Hauptfenster und Projektfenster); ein Klick oder View › Change Language Mode… öffnet
  eine Liste zum Tippen (alle Typen, für die NetBeans Editor-Einstellungen hat, dazu Plain Text; beim Tippen zuerst der
  Name, wie getippt, dann Namen, die so anfangen, dann solche, die es enthalten). Die Wahl gilt nur für dieses Dokument, die Datei bleibt offen:
  das Dokument bekommt den neuen MIME-Typ (NetBeans' Dokument übernimmt dabei die Einstellungen des Typs), der Lexer startet
  neu, die Parsing-API legt eine neue Quelle an; der Editor bekommt das Kit des Typs (`JEditorPane.setEditorKit`) und dann
  sein Dokument zurück, worauf NetBeans Highlighting (auch Ebenen nur eines Typs, z. B. TextMates), Faltungen, Completion und
  Aktionen für den neuen Typ aufbaut. Cursor und Scrollstelle bleiben. Andere Dateien des Typs bleiben, wie sie sind; der
  eigene Typ der Datei ist markiert und schaltet zurück. Alles über öffentliche APIs (Swing, Dokument-Eigenschaften,
  Lexer-SPI `MutableTextInput`, Parsing-API).
  Grenzen: Beim erneuten Öffnen gilt wieder der Typ der Datei. Fenster, die NetBeans für den Dateityp hat (Navigator,
  Vorschau von Markdown), bleiben die des Dateityps.
  Die Statusleiste zeigt Name und Typ, z. B. „Java (text/x-java)“.
  Behoben: Wechsel mit dem Cursor weit hinten (z. B. Java → C++) warf `BadLocationException` in NetBeans'
  Zeilen-Highlighting: für einen Augenblick hat der Editor ein leeres Dokument. Der Cursor steht dabei jetzt auf 0 und kommt
  danach zurück. Ein Typ ohne eigenes Kit (C++ ohne sein Modul) bekommt NetBeans' Plain-Kit
  (`CloneableEditorSupport.getEditorKit`).

- [x] **Zoom eindeutig benannt**: unsere Befehle heißen „Zoom IDE In“, „Zoom IDE Out“, „Reset IDE Zoom“, die Option „IDE Zoom“. Das
  andere „View: Zoom In“ der Palette ist NetBeans' Zoom des Bildbetrachters (wirkt nur bei offenem Bild); die Palette zeigt
  dazu „Image Viewer“. Einen Zoom-Befehl für den Editor hat NetBeans nicht (dort Alt + Mausrad).
- [x] **Behoben: Klick in die Stufen einer Einstellung in der Palette** (Zoom 70 … 200) schaltete nur eine Stufe weiter; jetzt
  gilt die angeklickte. Breite und Klickstellen werden mit derselben Schrift gemessen, mit der die Stufen gemalt werden.

- [x] **Gleiche Abstände in der Seitenleiste** (`Spacing`): die Pfeile der obersten Ebene eines Baums (Explorer, Source
  Control, Suche) stehen unter dem Pfeil des Abschnittskopfs; über dem ersten Abschnitt 4 px Luft zum Tab. Folgt dem Zoom.

- [x] **Sticky Scroll in Bäumen** (`StickyScroll`, wie VS Code): beim Scrollen bleiben die Eltern der ersten Zeile oben stehen,
  außen zuerst (Großeltern, Eltern …, höchstens sieben), mit Schatten darunter. Endet der Teilbaum eines Elternknotens, schiebt
  der nächste Knoten ihn hinaus; ein Kind rutscht dabei hinter seinen Elternknoten. Ein Klick auf eine Zeile zeigt den Knoten
  im Baum an seiner Stelle und wählt ihn aus. Für jeden Baum in einem Scrollbereich, auch NetBeans' eigene: ein Baum bekommt
  es, sobald er gezeigt wird (AWT-Ereignis „gezeigt“, öffentliche Swing-API). Option „Sticky Scroll in Trees“ (an).

- [x] **Karte eines Terminals** (`TerminalCard`, wie VS Codes Hover): nach kurzem Verweilen über dem Namen des Terminals bzw.
  seiner Zeile in der Liste: Name, Prozess-ID, Befehlszeile (wie gestartet, Argumente mit Leerzeichen in Anführungszeichen),
  Shell-Integration (Ja, sobald die Shell Prompt-Marken sendet: OSC 633 wie VS Code oder OSC 133; eigene Skripte schleusen wir
  nicht ein). „Show Environment Contributions“: was das Terminal der Shell in die Umgebung gibt (Profil, `TERM`,
  `TERM_PROGRAM`). „Show Details“: alles, dazu Startordner, Startzeit und was in der Shell läuft (PID, Programm), zum Kopieren.
  Beide Fenster sind nicht modal. Die Karte geht, wenn die Maus weder über ihr noch über dem Namen ist; sie ersetzt den Tooltip.

- [x] **Hand-Cursor über Klickbarem** (`HandCursor`, wie VS Codes Pointer), in allen Fenstern: Buttons (auch Toggle, Checkbox,
  Pfeil einer Auswahlliste), nicht editierbare Auswahllisten, Tabs eines `JTabbedPane` und die Zeilen von Listen und Bäumen
  (ganze Breite, nicht darunter). Menüpunkte behalten den Pfeil wie in VS Code; deaktivierte auch. Ein Cursor, den eine
  Komponente selbst setzt, bleibt. Ein AWT-Maus-Listener, öffentliche API; verlässt die Maus die Komponente, nimmt er seinen
  Cursor zurück (Kinder erben ihn sonst). Sticky-Scroll-Zeilen zeigen die Hand. Eigene Links, Karten und Kopfzeilen setzen
  sie schon selbst.

- [x] **Toasts deutlicher**: Rahmen in der Akzentfarbe (wie ein fokussierter Button), links ein Streifen in der Farbe der
  Schwere (Fehler rot, Warnung gelb, sonst Akzent), im Dunkeln ein Ton heller als die Popups (die Editorfarbe haben),
  im Hellen weiß mit kräftigerem Schatten. „Show Details“ ist ein Akzent-Button.

- [x] **Löschen rückgängig** (`UndoDelete`): Delete in einem Baum der Seitenleiste kopiert die ausgewählten Dateien und
  Ordner eines Projekts vorher (nicht Build-Ausgaben: Sharability; höchstens 50 MB). Sind sie wirklich weg (nach
  NetBeans' Bestätigung oder Safe Delete; ein Datei-Listener meldet es), bietet eine Benachrichtigung „Undo“ an, so lange
  wie eingestellt; danach geht sie samt Kopie. Löschungen kurz nacheinander: eine Benachrichtigung. Optionen „Undo Delete“
  (an) und „Undo Delete Time“ (10 … 300 s, 30). Öffentliche APIs: die Delete-Aktion des Explorers, umhüllt. Grenze: Löschen
  in NetBeans' eigenen Fenstern (Projects, Files) bleibt ohne Undo; der Eingriff dort ginge nur über die Interception-SPI
  von masterfs, die NetBeans nur befreundeten Modulen öffnet.

- [x] **Find in Projects in der Seitenleiste** (`FindInProjects`): Strg+Umschalt+F und Edit › Find in Projects öffnen die
  Suche der Seitenleiste des Fensters statt NetBeans' Dialog; markierter Text (eine Zeile) kommt ins Suchfeld. Darunter
  die Auswahl des Bereichs wie im Dialog, mit NetBeans' eigenen Bereichen (`ComponentUtils.adjustComboForScope`, öffentliche
  API): Open Projects (im Projektfenster: dessen Projekte), Main Project, Current Project, Selection, Open Files, Browse….
  Dateien zum Ein-/Ausschließen gelten weiter.

- [x] **Behoben: Editor scrollt mit dem Touchpad zu weit** (`LookRefresh.wheelOnce`). Gemessen im E2E: zehn kleine
  Touchpad-Schritte scrollen 50 px, nach zwei Theme-Wechseln 150 px, über Editor und Outline gleich. Ursache ist nicht die
  Outline: NetBeans' `DocumentViewOp$MouseWheelDelegator` hängt sich bei jedem UI-Wechsel des Scrollbereichs noch einmal an.
  Ein schon offener Editor scrollte so nach jedem Theme-Wechsel um ein Mal mehr, ein danach geöffneter nicht. Jetzt bleibt
  nach dem UI-Wechsel ein Handler.

- [x] **Editor-Tabs anheften** (`PinnedTabs`, `PinTab`): „Pin Tab“ / „Unpin Tab“ im Kontextmenü des Tabs, dazu Window › Pin or
  Unpin Editor Tab. Ein angehefteter Tab steht links, hat eine Nadel vor dem Symbol und kein X; Close, Close All und Close
  Other lassen ihn offen (`PROP_CLOSING_DISABLED`, öffentlich). Gemerkt je Datei, gilt also nach dem Neustart weiter.
  Angeheftete Tabs sind eine eigene Gruppe: NetBeans' Sortierung (Options › Appearance › Document Tabs, `editor.sort.tabs`)
  gilt innerhalb der Gruppe und innerhalb der übrigen Tabs.

- [x] **Fester Bereich für angeheftete Tabs** (`PinnedArea`, wie in Chrome): links neben der Tab-Zeile, durch eine Linie
  getrennt; er bleibt stehen, während die übrigen Tabs scrollen. Gemalt mit dem Renderer der Tab-Zeile, also gleiches
  Aussehen; Klick, Kontextmenü, Tooltip und der Punkt für Ungespeichertes gehen auch dort. Höchstens die halbe Breite, dann
  werden die Namen gekürzt. Grenze: nur für NetBeans' Tabs mit Optionen (Ordnername, Projektfarbe …) in einer Zeile. Bei den
  normalen Tabs und bei mehreren Zeilen steht die Gruppe links, scrollt aber mit.

- [x] **Deaktivierte Plugins ausgegraut** (`PluginCell`): Name, Version und Beschreibung sind zum Hintergrund hin gemischt; der
  Knopf behält seine Farbe.

- [x] **Focus Mode auf der Kopfzeile**: steht der Cursor in der Zeile, in der eine Methode oder Klasse beginnt, gehört diese zum
  hellen Teil. Bisher galt dort der Block außen herum.

- [x] **Punkt statt X bei Ungespeichertem** (`UnsavedTabs`, wie VS Code): solange eine Datei nicht gespeichert ist, zeigt ihr Tab
  einen Punkt; mit der Maus auf dem Punkt ist das X da und schließt. Eine eigene Schicht über der Tab-Zeile malt ihn und lässt
  die Maus durch; für NetBeans' normale Tabs und für die mit Optionen (Multi-Row, Ordnername …).

- [x] **Schwebender Navigator**: ersetzt durch „Go to Symbol in Editor“ und den Bereich Navigator (2za).

- [x] **Exceptions als Toasts**: alles, was in den Notifications steht, ist auch ein Toast. NetBeans meldet Exceptions mit
  `Priority.SILENT`; solche hatten wir übergangen. Eine Exception, während man in einem Projektfenster arbeitet, zeigt nur
  dieses (Toast und Notifications); NetBeans bekommt sie nicht, sonst stünde sie auch im Hauptfenster. Grenze: es zählt das
  aktive Fenster, eine Exception weiß nicht, woher sie kommt. Eine lange Meldung endet mit „...“, ihr „Show Details“ gibt es nur einmal.

- [x] **Commit der Zeile: Cursor und Karte** (`LineBlame`, `BlameCard`): der Cursor steht am Ende des Codes, vor dem Hinweis.
  Dieser ist jetzt eine Komponente hinter dem Zeilenende statt virtuellen Texts. Verweilen zeigt eine Karte wie in VS Code:
  Autor mit Mail, relatives und genaues Datum, ganze Nachricht, geänderte Dateien und Zeilen, Links Open Changes, Copy Commit ID,
  Open on GitHub. Terminal-Karte und diese teilen sich `HoverCard`.

- [x] **Focus Mode in allen Sprachen** (`Blocks`): bisher nur aus NetBeans' Faltungen; für Go, C# und andere liefert NetBeans
  keine. Hat eine Datei keine, gilt die Einrückung: Kopfzeile, Rumpf, schließende Zeile, auch mit `{` in eigener Zeile (C#)
  oder `end` (Ruby).

- [x] **Workspace-Farben** (`WorkspaceColors`): Titelleiste und Activity Bar eines Fensters in einer Farbe. View › Workspace
  Color…: oben zwei Häkchen, die nichts miteinander zu tun haben: „Automatic for Every Window“ (Farbe nach dem Projektnamen,
  an) und „No Color for the Main Window“ (aus); beide stehen auch in den Optionen. Darunter die Farbe dieses Fensters: Default,
  keine, zehn Farben oder eine eigene. Unter der Maus zeigt das Fenster die Farbe schon, gewählt ist sie erst mit dem Klick. Die Farbe wird so weit abgedunkelt bzw. aufgehellt, dass Text und Symbole lesbar bleiben (WCAG AA);
  gemerkt je Projektordner.

- [x] **Farbthemen von FlatLaf** (`ColorThemes`, `ThemeSwitch`): Option „Color Theme“ mit VS Code (Standard), den sechs Themen aus
  FlatLaf selbst und 46 aus `flatlaf-intellij-themes` 3.7.2 (als `*.theme.json` samt Lizenzen im Modul, kein weiteres JAR).
  Apply wechselt ohne Neustart, wie Hell/Dunkel; auch in der Palette („Color Theme: …“). Unsere eigenen Farben leiten sich dann
  aus denen des Themas ab (`ThemeKeys.properties`), Farben mit Bedeutung (Git, Diff, Debugger) bleiben. Grenze: die
  Syntaxfarben im Editor sind die von FlatLaf Dark oder Light, je nachdem, ob das Thema dunkel ist. Der Hell/Dunkel-Knopf
  führt zu VS Codes Farben zurück.
- [x] **Vorschau eines Themas** (`ThemePreview`, `ThemeSample` als Matisse-Formular): unter der Auswahl in den Optionen ein Bild der
  üblichen Elemente (Activity Bar, Baum, Tabs, Felder, Knöpfe) mit den Werten des Themas, auch für das unter der Maus in der
  offenen Liste. Echte Komponenten, über FlatLafs `runWithUIDefaultsGetter` gemalt; das benutzte Thema bleibt.
- [x] **Mausrad in den Optionen** (`PageMarks`): ein Scrollbereich in einer Seite, der nichts zu scrollen hat, verschluckte das
  Rad; jetzt scrollt die Seite.

- [x] **Strg+P** (`FileProvider`, `RecentFiles`): ohne Eingabe nur „Open Editors“ und „Recently Closed“ (über Neustarts gemerkt,
  höchstens 20); „Recently Used“ gibt es nur noch bei Befehlen (Strg+Umschalt+P). Mit Eingabe: offene Dateien, das gewählte
  Projekt, „Other Projects“, „Other Files“ (geschlossene außerhalb der Projekte). Was den Text so enthält, wie er getippt ist,
  kommt vor dem, was nur seine Buchstaben hat; das steht dann ganz unten unter „Similar Names“.

- [x] **Optionen**: die Kategorien von VS Code Look sind Knoten im Baum des Optionen-Fensters; die eigene Suche der Seite ist weg.
  Behoben: `StackOverflowError`, wenn eine Seite (z. B. ColorCodesPreview) in `isValid()` selbst eine Änderung meldet.

- [x] **Editor-Tabs scrollen weich** (`TabScrolling`): NetBeans bewegt die Zeile um ganze Tabs. Jetzt folgt sie dem Touchpad auf den
  Pixel und gleitet beim Mausrad, wie FlatLafs Tabs. Grenze: nur für Tabs mit Optionen in einer Zeile; NetBeans' normale Tabs
  können nur ganze Tabs.

- [x] **Zeilennummern in der Vorschau der Outline**, in Schrift und Farbe des Editors; geschlossene Faltungen und umgebrochene
  Zeilen zählen richtig.

- **Kein Fehler von uns: keine Faltungen in Java-Testdateien.** Faltungen in `src/test` und `src/main` sind mit dem Plugin gleich
  (E2E). In der IDE des Nutzers wartet der Faden, der sie baut (`Editor Parsing Loop`), auf die Parser-Sperre, die
  `RepositoryUpdater` mit dem JavaScript-Indexer hält (Thread-Dumps über mehr als zwei Minuten). Bis das Indexieren fertig ist,
  bekommt keine neu geöffnete Java-Datei Faltungen. Last macht dort auch ein AngularJS-Plugin
  (`com.github.mdolk.ng.netbeans`), das bei jeder geänderten JS-Datei seinen Cache neu baut.

## 2za. Runde: Projektgruppen, Navigator als Bereich, Go to Symbol

- [x] **Projektgruppen** (`groups/`, Abschnitt „Project Groups“ im Explorer): jede Gruppe mit Farbe und ihren Projekten, zuletzt
  „Workspace“ mit allen offenen Projekten des Fensters, auch denen in Gruppen. Er folgt dem Öffnen und Schließen, ist immer da
  und nicht löschbar; keine Gruppe kann so heißen. Ein Projekt darf in mehreren Gruppen sein; geschlossene bleiben darin und sind
  blass. Mehrere Projekte wählen, Kontextmenü „Project Groups“: neue Gruppe daraus, oder ein Haken je Gruppe. Menü einer Gruppe:
  Open Group (sie wird zum Workspace, die übrigen Projekte schließen; die Meldung „Workspace replaced“ holt mit „Restore“ den
  letzten zurück), Add to Workspace, Open in New Window, Add Projects… (Projektauswahl, öffnet nichts), Edit, Duplicate, Delete.
  Eine Kopie ist unabhängig. Löschen schließt nichts; die Entf-Taste fragt dasselbe wie das Menü. Ein neues Fenster für eine
  Gruppe beginnt mit dem Explorer.
- [x] **Dialog** (`GroupPanel`, Matisse) statt NetBeans' Dialog hinter File › Project Groups…: Name, Farbe, dazu der ganze
  Workspace, einzelne Projekte, über „Add Projects…“ auch nicht offene, oder keine (leere Gruppe). Name und Icon der Projekte wie im
  Explorer. NetBeans' eigene Gruppen haben keine öffentliche Schnittstelle; freie Gruppen werden einmal
  übernommen, danach sind unsere davon getrennt (`projectGroups` in settings.json).
- [x] **Leeres Projektfenster**: Knopf „New Window“ im Kopf von Projects, auch ohne offenes Projekt.
- [x] **Workspace-Farben ab Werk an**; „No Color for the Main Window“ bzw. die Option `view.workspaceColorsMain` lässt das
  Hauptfenster ohne Farbe, unabhängig vom Projekt.
- [x] **Navigator** (`NavigatorView`) ist ein Bereich wie die anderen: er öffnet allein und schließt die übrigen, sein Abschnitt
  lässt sich in andere Bereiche ziehen. Im Hauptfenster zeigt er NetBeans' Panel selbst samt Filter-Knöpfen, beim Suchen und in
  Projekt-Fenstern einen Baum derselben Knoten. NetBeans' Befehl Window › Navigator (Strg+7) öffnet ihn.
- [x] **Go to Symbol in Editor** (`GoToSymbol`, Strg+Alt+F12, Navigate-Menü) ersetzt den schwebenden Navigator: Liste in der Mitte des
  Fensters, aussehend wie die Auswahl der Sprache, ohne Titelleiste und ohne Auswahl des Panels. Tippen filtert, Enter oder Klick springt hin und
  schließt, Escape und Fokusverlust schließen.
- [x] **Ein Hauptpunkt zur Zeit**: Debugging, Test Results und Fenster fremder Plugins schließen beim Öffnen alles andere in der Spalte,
  nicht nur die Bereiche. Ein Fenster, das der Nutzer woandershin gezogen hat, bleibt dort.
- [x] **Farben nach dem Themenwechsel** (`LiveColors`): die Farben von Tabs und Speicheranzeige hängen jetzt an der Farbtabelle, nicht am
  Look and Feel. Das wird gesetzt, bevor seine Farben da sind; wer genau dann malte, behielt die alten.

## 2zb. Runde: Menüleiste mit „…“

- [x] **Menü der Titelleiste** ist eine Auswahl (`titleBar.menu`): `burger` (☰, Standard), `overflow` (Menüleiste mit
  „…“) oder `full` (alle Menüs). Bei `overflow` stehen links so viele Menüs, wie neben das mittige Suchfeld in voller
  Breite passen; die übrigen stehen in ihrer Reihenfolge hinter „…“. Passen alle, gibt es keinen Knopf; passt keins,
  ist es ☰. Neu berechnet wird, wenn sich die Breite des Fensters ändert (`BurgerMenu.arrange`).
- [x] Projekt-Fenster folgen derselben Einstellung. Ein altes `titleBar.burgerMenu: false` wird zu `full`.
- [x] **Navigator ohne offene Datei**: `NullPointerException` behoben (`List.of().indexOf(null)`, `NavigatorViewTest`);
  der Filter verträgt Knoten ohne Namen.
- [x] **Members und File Members** von NetBeans (`Strg+Umschalt+F12`, `Strg+F12`) öffnen „Go to Symbol in Editor“ (über den Layer).
  Vorher: `IllegalArgumentException: Panel is not available for activation`, weil NetBeans' eigenes Fenster zu bleibt.
  `Strg+Umschalt+F12` zeigt damit immer die Datei des Editors, nicht mehr den Typ am Cursor.
- [x] **Sticky Scroll im Editor**: `IndexOutOfBoundsException` behoben, wenn nur der Schatten unter den Zeilen neu gemalt wurde.

## 2zc. Runde: Statusleiste, Terminal und Ziehkanten in jedem Fenster

- [x] **Branch links in der Statusleiste** (`BranchLabel`) im Hauptfenster und in jedem Projekt-Fenster: vom Repository
  dessen, was im Fenster zuletzt benutzt wurde (selektiertes Projekt oder Datei im Editor, siehe 2zh), sonst vom Projekt des
  Fensters. Folgt `HEAD`. Ein Klick öffnet NetBeans'
  Dialog zum Wechseln (`SwitchBranchAction`) über diesem Fenster. Außerhalb eines Repositorys ist nichts zu sehen.
- [x] **Open in Terminal** von NetBeans (Projektmenü, Tools-Menü einer Datei, `Alt+Shift+K`) öffnet in einem Projekt-Fenster
  dessen eigenes Terminal (`NetBeansTerminalAction`, über den Layer). Im Hauptfenster seit 2zf das integrierte Terminal.
- [x] **Ziehkanten** liegen auf der sichtbaren Linie: zwischen zwei Abschnitten 4 px darüber und darunter
  (`Section.edge`), in Projekt-Fenstern zwischen Seitenleiste und Editoren statt innerhalb der Seitenleiste.
- [x] **Handcursor** auch über den klickbaren Teilen der Statusleiste (Branch, Zeilenende, Cursorposition, Benachrichtigungen).

## 2zd. Runde: Ignorieren in Source Control

- [x] **Add to .gitignore** im Rechtsklick-Menü der Änderungen, nur bei noch nicht versionierten Dateien (`U`): Untermenü mit
  der Datei, allen Dateien ihrer Endung und ihrem Ordner. Auf einem Ordner mit solchen Dateien direkt der Ordner. Die Zeile
  kommt ans Ende der `.gitignore` im Repository (`GitChanges.ignore`), der Rest der Datei bleibt unverändert.

## 2ze. Runde: Änderungsliste wie in VS Code

- [x] **Rechte Seite der Zeilen** (`ChangeRows`): Buchstabe der Datei in seiner Farbe, am Ordner ein Punkt in der Farbe der
  wichtigsten Änderung darin (Konflikt, geändert, neu, gelöscht), an der Gruppe die Anzahl. Die Namen haben die Textfarbe.
  Lange Namen enden mit „...“, der ganze Pfad steht im Tooltip.
- [x] **Aktionen unter der Maus**: Datei öffnen, verwerfen und vormerken, bei vorgemerkten zurücknehmen; an Ordnern und
  Gruppen für alle Dateien darin. Verwerfen fragt wie im Menü nach.
- [x] **Diff im richtigen Fenster**: Er öffnet in dem Fenster, in dem geklickt wurde (`ProjectWindows.activeEditorMode`), nicht
  erst im Hauptfenster. Ein Doppelklick öffnet ihn einmal.
- [x] **Dateien im richtigen Fenster**: Sie öffnen gleich im Fenster ihres Projekts, ohne Projekt in dem, das benutzt wird
  (`DocumentWindow`, NetBeans' `ModeSelector`). Vorher öffneten sie im Hauptfenster und wurden danach verschoben.
  Auch bei der ersten Datei eines leeren Projekt-Fensters bleibt das Hauptfenster dahinter.

## 2zf. Runde: Terminals über einen Neustart, Sticky Scroll ab dem ersten Pixel und im Editor

- [x] **Terminals kommen nach einem Neustart wieder** (`TerminalStore`), im Hauptfenster und in jedem Projekt-Fenster: Gruppen,
  Namen, Shell, Startordner, das gewählte Terminal und die letzten 100 Zeilen Ausgabe (ohne Farben) über dem Bildschirm, darunter
  „History restored“. Die Shells selbst enden mit der IDE und starten neu; was in ihnen lief, läuft nicht weiter. Gespeichert
  bei jeder Änderung und beim Beenden in `var/vscodelook/terminals.json` im Benutzerverzeichnis, als Klartext. Option „Restore
  Terminals“ (an); aus: nichts wird behalten, die Datei wird gelöscht.
- [x] **Zeilen über dem Bildschirm** bleiben unter Windows beim Vergrößern dort, solange der Bildschirm nicht voll ist. JediTerm
  holte sie herunter, ConPTY schrieb darüber.
- [x] **Open in Terminal** von NetBeans öffnet auch im Hauptfenster das integrierte Terminal. NetBeans' eigenes bleibt nur für
  Ordner, die nicht auf diesem Rechner liegen. Den zweiten Befehl „Open in Integrated Terminal“ gibt es nicht mehr.
- [x] **Breite der Terminal-Liste** bleibt, wie sie gezogen wurde, auch beim Wechsel des Terminals und nach einem Neustart
  (`terminal.listWidth`).
- [x] **Sticky Scroll in Bäumen ab dem ersten Pixel**: ein offener Ordner bleibt sofort stehen. Vorher erst, wenn seine ganze
  Zeile weg war.
- [x] **Sticky Scroll im Editor** (`EditorSticky`): die ersten Zeilen der Blöcke, in denen der obere Rand steht (Klasse, Methode,
  `if`, Tag …), bleiben oben, höchstens fünf und höchstens der halbe Editor, vom Editor selbst gemalt, rechts ihre Zeilennummer.
  Das Ende eines Blocks schiebt seine Zeile hinaus. Ein Klick setzt den Cursor auf die Zeile. Ein Cursor, der unter die Zeilen
  gerät, wird freigescrollt. Die Blöcke kommen aus der Einrückung (`BlockLines`), also in jeder Sprache gleich; Kommentare zählen
  nicht. Option „Sticky Scroll in Editors“ (an), auch unter View › Appearance › Sticky Scroll.

## 2zg. Runde: Git im Terminal, Diff

- [x] **Git-Befehle im Terminal werden bemerkt**: Source Control beobachtet auch `.git/index` (add, reset) und die Branches
  (fetch, push); den Index nur, solange das installierte `git` liest, NetBeans' Bibliothek schreibt ihn selbst. Beobachtet wird
  auch ab dem ersten Terminal eines Fensters. NetBeans' eigenes Git merkt es selbst (E2E: nach etwa 6 s).
  Grenze: Worktrees und Submodule, deren `.git` eine Datei ist.
- [x] **Ein Tab je Diff**: Derselbe Diff nutzt in seinem Fenster den offenen Tab wieder; der Inhalt wird nur ersetzt, wenn sich
  `HEAD` oder die Datei geändert haben.
- [x] **Kräftigere Diff-Farben**: nach denen von NetBeans, Text bleibt lesbar (`LightContrastTest`). Theme-Version 15.

## 2zh. Runde: Das selektierte Projekt zählt

- [x] **Zuletzt benutzt gewinnt**: Ein Klick auf ein Projekt (oder etwas darin) im Baum macht es zum aktuellen Projekt, die
  Arbeit im Editor danach das Projekt der Datei. Vorher blieb es beim ersten Klick das der Datei, weil der Baum seine Auswahl
  meldete, bevor er den Fokus hatte.
- [x] **Branch in der Statusleiste** folgt dem in jedem Fenster. Projekt ohne Repository: kein Branch.
- [x] **Build, Clean and Build, Run, Debug, Test** nehmen dieses Projekt. In Projekt-Fenstern sieht NetBeans nur den offenen
  Tab; dort übernimmt `ProjectCommands` die Tasten im Baum, das Menü und die Werkzeugleiste. Kann das Projekt den Befehl
  nicht, wird kein anderes gebaut. Ein von Hand gesetztes Hauptprojekt („Set as Main Project“) hat im Hauptfenster weiter
  Vorrang, wie in NetBeans.

## 2zi. Runde: Leichte Projektgruppen, Bäume springen nicht

- [x] **Projekte in Projektgruppen** sind nur Name und Icon, nicht aufklappbar; vom Inhalt wird nichts geladen. Geschlossene
  Projekte werden dafür nicht geladen, ihr Icon kommt aus der Projekterkennung. Das Menü eines offenen Projekts bleibt das
  des Abschnitts Projects.
- [x] **Ein Zweig geht dort auf, wo er steht**, in jedem Baum, auch in denen von NetBeans, das ihn sonst nach oben scrollt.
  Unabhängig von der Option „Sticky Scroll in Trees“; feste Zeilen gibt es nur durch Scrollen.

## 2zj. Runde: Ein Projekt-Fenster bleibt ohne Dateien

- [x] **Dasselbe Fenster, dieselbe Farbe**, wenn die letzte Datei schließt, einzeln oder mit „Close All Documents“. NetBeans
  entsorgt ein Fenster zusammen mit seinem letzten Tab und meldet das erst danach; das Plugin öffnete ein neues, ohne Farbe.
  Jetzt öffnet der leere Editor unmittelbar vor dem Schließen: NetBeans nimmt dem Tab dann seine Marke `inCloseAll` ab, und
  die einzige Datei eines Fensters trägt sie (`ProjectWindows.markLast`).
- [x] **Der leere Editor lässt sich nicht schließen** (`PROP_CLOSING_DISABLED`); Close im leeren Fenster schloss sonst das Fenster.
- [x] **Muss NetBeans das Fenster neu bauen** (der letzte Tab wird herausgezogen, „Dock Window“), kommt es wieder, mit
  seiner Farbe. NetBeans meldet dabei nichts; vorher blieb es weg, bis irgendwo ein Tab schloss.

## 2zk. Runde: Plugins deaktivieren und löschen

- [x] **Disable/Enable und Delete hinter jedem installierten Plugin** (`PluginCell`). Was NetBeans nicht erlaubt, ist
  ausgegraut und sagt im Tooltip warum: Mitgeliefertes ohne Schreibrecht im Programmordner lässt sich nicht löschen.
- [x] **Ein Neustart führt es aus** (`PendingPlugins`). NetBeans legt solche Änderungen mit einer Marke „später“ ab
  (`update/deactivate/deactivate_later.txt`, bei Installationen `update/download/install_later.xml`). Sein Launcher übergeht
  sie, wenn die IDE sich selbst neu startet; sie kamen erst nach Beenden und neuem Start. Beim Beenden für einen Neustart
  (`var/restart`, von `LifecycleManager.markForRestart`) entfernt das Plugin die Marken, egal wer den Neustart auslöst.
- [x] **Bis dahin steht „Restart“ in der Zeile**; ein Klick startet neu.
- [x] **Abhängige Module gehen mit**, wie im Dialog von NetBeans; die Rückfrage nennt sie vorher.
- [x] IDE-E2E mit echtem Neustart, nur einzeln: `-Pe2eOnly="plugins: a disabled and a deleted one stay so after a restart"`.

## 2zl. Runde: Downloads, Reihenfolge und Seite eines Plugins

- [x] **Icons statt Text** für Disable (Verbotszeichen), Enable (Haken) und Delete (Mülleimer), der Name steht im Tooltip.
- [x] **Downloads** (`PluginPortal`): Weder die API noch der Katalog kennen sie. Gelesen werden die Listenseiten des Apache
  NetBeans Plugin Portals, im Hintergrund, nur wenn der Plugins-Bereich zu sehen ist und höchstens einmal am Tag; das Ergebnis
  liegt im Cache-Ordner. Zuordnung über den Dateinamen im Katalog (Artefakt des Portals), sonst über den Namen. Plugins, die
  das Portal nicht führt, haben keine Zahl. Ohne Netz oder bei geändertem Aufbau der Seiten fehlen nur die Zahlen.
- [x] **Sort By** im „…“-Menü und in den Einstellungen (`plugins.sort`): Name, Downloads, Recently Added, Enabled First,
  Disabled First. „Recently Added“ ist bei installierten die Zeit der Installation (`update_tracking`), sonst die laufende
  Nummer des Portals.
- [x] **Seite eines Plugins** (`PluginPage`) im Editorbereich des Fensters, zu dem der Bereich gehört; ein Tab für alle. Kopf
  mit Name, Version, Autor, Kategorie, Zustand, Downloads und Install oder Update, Disable/Enable, Delete; darunter
  Beschreibung und Details mit Links. Enter in der Liste öffnet sie auch. Der Fokus bleibt in der Liste.
- [x] Beschreibungen kommen aus dem Netz: Übrig bleiben Text, einfache Formatierung und http(s)-Links. Swings HTML-Ansicht
  würde sonst Klassen aus `<object>` erzeugen und fremde Bilder laden.

## 2zm. Runde: Links im Terminal

- [x] **Webadressen und Dateien sind Links** (`TerminalLinks`): Unterstrich unter der Maus, mit Strg (macOS: Cmd) die Hand,
  Strg+Klick öffnet. Adressen gehen in den Browser, Dateien in den Editor, mit Zeile und Spalte (`x:12:5`, `x(12,5)`,
  Pythons `"x.py", line 3`). Auch umbrochene Zeilen, volle Pfade mit Leerzeichen, `a/` und `b/` von git diff und Texte, denen
  ein Programm eine Adresse mitgibt (OSC 8; der Tooltip zeigt das echte Ziel).
- [x] Eine Datei ist ein Link, wenn es sie gibt. Relative Pfade gelten ab dem Ordner, den der Prompt darüber zeigt (cmd,
  PowerShell, Git Bash), sonst ab dem Ordner der Shell (Linux) oder dem, in dem das Terminal startete.
- [x] Pfade auf anderen Rechnern (`\\server\…`) werden nicht geprüft: Schon die Maus darüber würde Windows dort anmelden.
- [x] **Strg+C und Enter mit Markierung** kopieren sie und heben sie auf; die Shell bekommt beides nicht, auch nicht bei
  gehaltener Taste. Ohne Markierung bricht Strg+C ab wie immer.
- [x] Eigene Lösung statt der Link-Filter von JediTerm: Die überschreiben die Farben der Programme und folgen jedem Klick.

## 2zn. Runde: Schnell-Editor ohne IDE

- [x] **Eigenes kleines Programm** (`quick.QuickEditor`, seit Runde 2zq mit NetBeans' Editor): öffnet eine Datei in etwa
  anderthalb Sekunden, während NetBeans zu ist. Plugins laufen erst in der geladenen IDE, darum ein eigener Start.
- [x] **Option „Quick Editor for Windows“** (Kategorie View, Vorgabe aus): `QuickEditorSetup` kopiert die nötigen Jars nach
  `<userdir>/vscodelook-quick` (offene Jars hielten sonst den Updater auf) und trägt ihn mit `reg import` unter
  `HKCU\Software\Classes` ein: „Öffnen mit“ je Dateityp und ein Eintrag im Kontextmenü jeder Datei. Kein Administrator nötig.
  Option aus oder Plugin deinstalliert: beides ist wieder weg. Als Standard für einen Dateityp wählt ihn der Nutzer selbst.
- [x] **Läuft NetBeans**, geht die Datei gleich dorthin (`--open`). Erkannt an der Sperre auf `<userdir>/lock`.
- [x] **„Open in NetBeans“** startet die IDE mit Datei und Zeile. Das Fenster bleibt, bis die IDE da ist (`ready`).
- [x] **Syntaxfarben** (`structure.SyntaxColors`) für alle Sprachen mit Grammatik aus einem Satz Regeln, in einem eigenen Thread.
  Bis 2 Millionen Zeichen.
- [x] Speichern erhält Kodierung, BOM und Zeilenenden; Rückfrage, wenn ein anderes Programm die Datei geändert hat oder die
  Kodierung ein Zeichen nicht kennt. Dateien mit Null-Zeichen sind nur lesbar.
- [x] Aussehen wie die IDE: hell oder dunkel, `FlatLaf.properties`, Schrift der Editoren.
- [ ] Nicht enthalten: mehrere Dateien in einem Fenster, Linux und macOS.

## 2zo. Runde: Schneller Start

Gemessen in einer Kopie eines echten Profils: 41 offene Projekte, 9 NetBeans-Klone, 106 TextMate-Sprachen.
Option „Fast Start“ (Kategorie Projects, Vorgabe an). Nur offizielle Schnittstellen, keine Reflection.

- [x] **TextMate-Sprachen** (`startup.LanguagesAtStart`): NetBeans löscht und schreibt sie bei jedem Start neu (106 Sprachen: 35 s),
  und der Start wartet darauf. Jetzt nur, wenn sich Sprachen, Grammatiken oder das Modul geändert haben oder eine Datei fehlt.
  `@ServiceProvider(supersedes = …)` nimmt die Aufgabe von NetBeans aus dem Start, der Layer hält sie als Instanz bereit. Beide
  nennen eine interne Klasse beim Namen; ein E2E-Schritt schlägt an, wenn NetBeans sie umbenennt.
- [x] **JARs nicht geöffneter Projekte** (`startup.JarsOfClosedProjects`): NetBeans geht von jedem JAR zu den Quellen, lädt deren
  Projekt und dessen Bibliotheken, bis jedes Modul eines großen Repositorys indiziert ist. Jetzt zählen die Quellen nur, wenn ihr
  Projekt offen ist. „Go to Declaration“ und der Debugger finden sie weiter. Folge: Eine Änderung in einem nicht geöffneten Projekt
  sehen andere erst nach dessen Build, und „Go to Type“ und „Find Usages“ suchen nicht in dessen Quellen.
- [x] **Quellordner** (`startup.FastStart`): Ordner, die der Index kennt, gelten beim Start als unverändert
  (`netbeans.indexing.noRootsScan`, ein Schalter von NetBeans; ein selbst gesetzter Wert bleibt). Ist der Index bereit, vergleicht
  `IndexingManager.refreshAllIndices` ein Projekt nach dem anderen, die mit offenen Dateien zuerst.
- [x] Die Dateiliste der Palette entsteht erst danach: Sie hielt das Laden der Projekte auf.
- [ ] Bleibt bei NetBeans: das Laden der Projekte selbst, vor allem von Modulen der NetBeans-Klone.

## 2zp. Runde: Unscharfe Suche im Navigator

- [x] **Navigator und „Go to Symbol in Editor“** finden wie die Palette (`Fuzzy`): Die Buchstaben müssen in ihrer Reihenfolge
  vorkommen, „bs“ findet `baseSize`. Die Reihenfolge der Knoten bleibt; ausgewählt ist der beste Treffer, der Text am Stück zählt
  mehr als verstreute Buchstaben.
- [x] **Getroffene Buchstaben** sind fett und in der Farbe der Palette (`FilteredNode.mark`), nur im Namen, nicht im Typ dahinter.
  Durchgestrichenes und Farben von NetBeans bleiben.

## 2zq. Runde: Der Schnell-Editor ist der Editor von NetBeans

- [x] **NetBeans' eigene Editor-Module** laufen in dem kleinen Programm ohne die IDE: Zeilennummern, Folding, Suchen und Ersetzen,
  Klammerpaare, Einrücklinien, Sonderzeichen. `QuickEditorSetup.modules()` sucht sie über die Abhängigkeiten der
  Module (`Modules`, `InstalledFileLocator`), sie bleiben, wo sie sind. Vom Plugin gibt es eine Kopie ohne `META-INF`: mit eigenem
  Layer (`quick/layer.xml`) und zwei Diensten, damit nichts startet, was in die IDE gehört.
- [x] **Outline und Sticky Scroll** sind dieselben Klassen wie in der IDE.
- [x] **Einstellungen des Nutzers** (`QuickPlatform.Config`): Schriften, Farben, Tasten und Tabweiten aus `<userdir>/config`, nur
  lesend. Gelesen wird nur die Sprache der Datei: Alle zusammen kosteten eine Sekunde. Änderungen bleiben im Speicher.
- [x] **Folding** (`structure.Folds`) aus Tree-sitter für alle Sprachen mit Grammatik: Klammern und Kommentare über mehrere Zeilen,
  in Sprachen ohne Klammern (Python, YAML, HTML, Markdown …) alles, was nach seiner ersten Zeile weitergeht. Je Zeile eines.
- [x] **Code Completion** (Strg+Leertaste, `structure.Words`): Symbole der Datei mit Parametern und Typ, Schlüsselwörter der
  Sprache, alle Wörter der Datei. Sucht wie die Palette, „bs“ findet `baseSize`.
- [x] **Tippen** (`QuickTyping`): zweite Klammer und Anführungszeichen, Einrücken nach `{`, `(`, `[` und in Python und YAML nach `:`.
- [x] **Kontextmenü** mit Bearbeiten, Suchen, Kommentar und Folding; das der IDE besteht aus Aktionen ihrer Fenster und Projekte.
- [x] **Startzeit**: Einstellungen und Schrift laden neben dem Fenster. Der erste Start nach einer Änderung dauert einige Sekunden,
  er schreibt das Klassenarchiv.
- [ ] Nicht enthalten: Completion nach Typen (Methoden anderer Klassen), Fehler, Formatieren. Das wissen nur die Sprachmodule der
  IDE mit einem Projekt. Auch andere Plugins laufen dort nicht.

## 3. Projekt öffnen: „Dieses Fenster / Neues Fenster“ (wie IntelliJ)

- [x] **File → Open Project…** (`Ctrl+Shift+O`, Toolbar-Button) wird über den Layer durch eine eigene Action ersetzt.
  Das Original wird nur ausgeblendet (`_hidden`) und kehrt bei der Deinstallation automatisch zurück.
- [~] Die Action zeigt den NetBeans-Projektwähler (`ProjectChooser.projectChooser()`).
- [~] Ist schon ein Projekt offen, erscheint ein Dialog:
  - Titel „Open Project“, Frage-Icon.
  - Text: „Open the project in this window, or in a new window?“
  - Checkbox „Remember my choice“.
  - Buttons: **This Window** (Standard), **New Window**, **Cancel**.
- [x] **This Window**: alle offenen Projekte schließen (`OpenProjects.close`), das neue öffnen. Kein Hauptprojekt mehr
  setzen: Es hätte beim Bauen Vorrang vor dem selektierten Projekt.
- [x] **New Window** in derselben Instanz (`ProjectWindows`): das Projekt öffnet zusätzlich (die anderen bleiben offen)
  und bekommt ein eigenes Fenster – ein getrennter Editor-Modus von NetBeans' Fenstersystem
  (`WindowManager.createModeFromXml`, öffentlich). Erster Tab ist der Projektbaum (`ProjectTreeWindow`, Auswahl steuert
  die Kontextaktionen), jedes Dokument des Projekts öffnet dort, egal von wo. Projekt schließen schließt das Fenster.
  Die Fenster bleiben über einen Neustart (Zuordnung in settings.json `state`). Keine zweite NetBeans-Instanz mehr.
- [—] Ein zweites komplettes Hauptfenster (Activity Bar, Seitenleiste, eigene Projektmenge) ginge nur mit einer
  umgebauten Kopie von `core.windows`; offene Projekte, Hauptprojekt, Auswahl, Output und Debugger sind in NetBeans
  ohnehin je Instanz global.
- [~] Mit „Remember my choice“ wird nicht mehr gefragt. Zurücksetzen per Action **Tools → Reset „Open Project“ Choice**.
- [x] **File › Open Recent Project** und das Projekte-Kontextmenü: eigene Aktion (`OpenRecentProjectAction`, Liste
  über die öffentliche API `RecentProjects`) ersetzt NetBeans' Eintrag per Layer; Klick fragt wie Open Project.
- [—] Welcome Screen (Dashboard): öffnet Projekte über eigene, nicht öffentliche Aktionen; ohne Hacks nicht änderbar.

**Projekt-Fenster als VS-Code-Fenster** (Runde 2j):
- [x] Menüleiste mit Burger-Menü (NetBeans' Menüs, aus der Hauptleiste geliehen) und Suchfeld; die Command Palette
  öffnet über dem aktiven Projekt-Fenster.
- [x] Activity Bar und Side Bar links: Explorer zeigt das eigene Projekt; Search, Source Control, Services, Plugins
  sind die Ansichten des Hauptfensters (wandern hinüber, solange sie dort gezeigt werden). Breite per Kante ziehbar.
- [x] NetBeans-Fenster der Activity Bar (Debugging, Test Results, Navigator) öffnen als Tabs im Projekt-Fenster.
- [—] (Ersetzt in 2t: nichts wandert mehr herüber.) **Panel-Fenster folgen als Tabs** (Entscheidung des Nutzers): Output, Notifications und alle anderen Fenster
  des unteren Bereichs wandern als Tab ins Projekt-Fenster, wenn sie dort geöffnet/aktiviert werden, und zurück an
  ihren Platz, wenn sie aus dem Hauptfenster benutzt werden. Grund: diese Fenster gibt es in NetBeans nur einmal,
  und ein schwebendes NetBeans-Fenster hat nur einen Tab-Bereich (keine Teilung Editor/Panel).

## 4. Deinstallation / Deaktivierung

- [x] `ModuleInstall.uninstalled()` entfernt die Activity Bar aus dem Hauptfenster (ohne Neustart).
- [x] Die Theme-Dateien werden zurückgesetzt. Der erste Install sichert Originaldateien in `config/VSCodeLook/original/`.
  Für eine Datei, die vorher nicht da war, legt er einen `.absent`-Marker an. Restore kopiert die Originale zurück,
  löscht die Plugin-Dateien und dann `config/VSCodeLook/`.
- [~] Danach erscheint die Benachrichtigung „Neustart“ (das LaF wird nur beim Start gelesen).
- [x] Die Layer-Änderungen (Action-Ersatz) verschwinden automatisch mit dem Modul.

## 5. Tests

Letzter Lauf (2026-12-23, + Runde 2za), nur Betroffenes: sechs Unit-Testklassen (20 Tests) grün, 18 IDE-E2E-Schritte grün. Kein Gesamtlauf.
Das E2E übernimmt beim ersten Start Einstellungen einer älteren NetBeans-Version, darunter Projektgruppen; der Schritt für die Gruppen
räumt sie vorher weg.

Davor: Letzter Lauf (2026-12-22, + Runde 2z): Unit + In-process 187/187 grün, IDE-E2E 103/105 im Gesamtlauf (drei Starts). Die zwei
roten Schritte lagen am Test (Git-Markierung um eine Farbstufe anders gerundet; Shells des vorigen Schritts noch offen),
danach mit ihren Vorstufen einzeln PASS. Das E2E schreibt Exceptions der IDE nach `result<n>.txt.exceptions.txt`; dort bekannt und
ohne unsere Beteiligung: `Children$Entry.hashCode()` in NetBeans' `FilterNode`, TextMate-Regex in tm4e.

Davor: Letzter Lauf (2026-12-16, + Runde 2s): Unit + In-process 110/110 grün, IDE-E2E zweimal 73/73 (je drei Starts). Bei gesperrtem
Bildschirm gibt Windows niemandem die Zwischenablage; der Options-Test übergeht genau diese Meldung.

Davor: Letzter Lauf (2026-12-16, + Runde 2r): Unit + In-process 104/104 grün, IDE-E2E 72/72 (drei Starts). NetBeans schließt seine
Optionen und setzt sie auf „General“ zurück, während es Funktionen aktiviert; der Schritt, der jede Seite öffnet, läuft
deshalb zuletzt.

Davor: Letzter Lauf (2026-12-16, + Runde 2q): Unit + In-process 99/99 grün, IDE-E2E 72/72 (drei Starts). Der unbekannte Dialog
aus Runde 2p war sehr wahrscheinlich NetBeans' Assistent für JavaFX.

Davor: Letzter Lauf (2026-12-15, + Runde 2p): Unit + In-process 94/94 grün. IDE-E2E im Gesamtlauf 62/63; im Schritt „Plugins
action“ war ein unbekannter Dialog offen, die Ansicht ging auf. Danach zweimal gezielt PASS, Ursache offen; der Test
nennt jetzt Klasse und Titel des Dialogs.

Davor: Letzter Lauf (2026-12-15, + Runde 2o): Unit + In-process 93/93 grün. IDE-E2E im Gesamtlauf 62/63; der eine Fehler war eine
veraltete Erwartung im Test (vier statt drei Werte bei „Open Project In“), danach einzeln PASS.

Davor: Letzter Lauf (2026-12-15, + Runden 2l bis 2n): Unit + In-process 92/92 grün, IDE-E2E 59/59 PASS im Gesamtlauf.

Davor: Letzter Lauf (2026-12-14, + Runde 2k): Unit + In-process alle grün (`gradlew build`), IDE-E2E 55/55 PASS im Gesamtlauf; der danach ergänzte Schritt „Abschnitt auf die Activity Bar“ einzeln: PASS.
Davor (2026-12-14, + Runde 2j und Projekt-Fenster-Rahmen): Unit + In-process 79/79 grün, IDE-E2E 51/52 PASS im Gesamtlauf; der eine Fehlschlag (Burger-Abstand) behoben und einzeln nachgeprüft: PASS.
Davor (+ größere Icons, Scrollbars wieder Standard): 74/74, IDE-E2E 49/49.
Davor (+ Projekt-Fenster, Änderungsbaum, Terminal-Optik, Explorer-Branch/Anzahl): 74/74, IDE-E2E 48/48.
Davor (+ Theme-Reparatur, früher Aufbau, Hover-Overlay, Options-Dialog): Unit + In-process 71/71 grün, IDE-E2E 45/45 PASS.
Davor (+ Ersetzen, Recent Project, Abschnittsreihenfolge): Unit + In-process 68/68 grün, IDE-E2E 42/42 PASS.
Davor (+ Umbau nach Features, Matisse, Options-UI): Unit + In-process 60/60 grün, IDE-E2E 41/41 PASS.
Davor (2026-12-14, + Terminal, runde Panes, Abschnitte verschieben): Unit + In-process 53/53 grün, IDE-E2E 38/38 PASS.
Davor (2026-12-13, + Plugins/Test-Panel): Unit + In-process-E2E 21/21 grün, IDE-E2E 24/24 PASS.
Davor (v2 + Light): Unit + In-process-E2E 18/18 grün (inkl. `ThemeParityTest`: jeder Dark-Key und jede
Dark-Editor-Datei hat ein Light-Gegenstück). `gradlew :vscode-look:e2e` 21/21 PASS über drei Starts:
1. Installation, 2. Dark aktiv, 3. `--laf FlatLightLaf`: Light aktiv, danach Deinstallation.

Unit-Tests (`gradlew :vscode-look:test`)
- [x] `TextReplaceTest` (wörtlich mit `$`/`\`, Regex-Gruppen, Datei schreiben), lokale Abschnittsreihenfolge in
  `SectionLayoutTest`; IDE-E2E „search: Replace All changes the file in the open project“.
- [x] `SectionLayoutTest`: Heimat-Bereiche, Sortieren, Verschieben und zurück, unbekannte Keys, eigener Inhalt zuerst,
  Drop-Ziel unter dem Zeiger (Stapel, Index, Einfügelinie). IDE-E2E: Favorites nach oben, nach Source Control und
  zurück, Drop-Ziel auf dem Activity-Bar-Icon; Schrift 14; Panes mit Karten-Rahmen.
- [x] Terminal: `TerminalProfilesTest` (`wsl -l -q` UTF-16 mit BOM, `/etc/shells`, Windows-Profile, SSH-Hosts),
  `TerminalSessionTest` (echte Shell im pty4j-Pseudo-Terminal, `echo` erscheint im JediTerm-Bildschirm),
  `TerminalPanelE2ETest` (neu, Split in dieselbe Gruppe, Liste, Umbenennen, Beenden), `ScmRepositoriesTest`
  (gemerktes Repository, sonst das erste).
- [x] IDE-E2E Terminal: Shell startet im Projektordner, `echo` und `cd` erscheinen; Split, Umbenennen, Aus-/Einblenden
  behalten die Shells; `openIn` öffnet im Repository; Kontextaktionen für Ordner und Projekte sind registriert.
- [x] `ThemeInstallerTest`: Installation schreibt alle Dateien mit den Attributen und sichert die vorhandenen.
- [x] `ThemeInstallerTest`: Restore stellt das Original wieder her und löscht Dateien, die vorher fehlten.
  Eine zweite Installation überschreibt das gesicherte Original nicht.
- [x] `ActivityBarTest` (UI, braucht ein Display): jedes Element bekommt 48×48 px und zeichnet sein Icon.
- [x] ~~`OpenProjectChoiceTest`~~: braucht die Projects-UI-Implementierung, deshalb im IDE-E2E (Schritt 4) abgedeckt.

E2E in-process (wie gitlogbeans: echte Swing-Komponenten und echte NetBeans-APIs, braucht ein Display; `src/test/.../e2e/`)
- [x] `ActivityBarE2ETest`: echte TopComponent (das Window System der Unit-Tests hat keine Modes,
  deshalb prüft das IDE-E2E das Zuklappen ganzer Modes). Klicks per MouseEvent auf die Tabs. Geprüft werden:
  Öffnen, Fokussieren, Zuklappen der ganzen Seitenleiste, Wiederherstellen, Aktiv-Markierung und
  das Badge bei einer geänderten Datei.
- [x] `OpenProjectE2ETest` (in-process): Dialog-Inhalt, Knopf → Entscheidung, gemerkte Wahl, leeres Recent-Menü.
  IDE-E2E: Open Project und Open Recent Project sind im Layer ersetzt.
- [x] ~~`UninstallE2ETest`~~ → im IDE-E2E (Schritt 5). Install, dann `uninstalled()`. Danach sind die Leiste weg und die Konfiguration gleich dem Original.

E2E v2 (neu, für Abschnitt 2)
- [x] In-process: `SideBarE2ETest`. Toggle per Klick, der Einzelmodus ersetzt den Bereich, der Mehrfachmodus stapelt,
  Hover öffnet nie eine Ansicht. Drag & Drop ändert die Reihenfolge und speichert sie.
- [x] In-process (in `SideBarE2ETest`): Abschnitte. Abschnitte klappen ein und aus, der Zustand wird gespeichert.
- [x] Unit: `TextSearchTest` (Groß/klein, Wort, Regex, Globs, Binärerkennung), `GitChangesTest`
  (temporäres Repo: Status-Einteilung staged/changes, Stage, Unstage, Commit).
- [x] IDE-E2E-Schritte: Seitenleiste statt NetBeans-Explorer, Bereich wechseln, Suche findet Text in Projekt a,
  Source Control zeigt eine Änderung in einem Git-Projekt, Deinstallation öffnet die NetBeans-Fenster wieder.

E2E im echten IDE (`gradlew :vscode-look:e2e`)
- [x] Der Task baut das Modul und kopiert das Userdir (Standard `%APPDATA%/NetBeans/31`, `-Pe2eUserdirTemplate=`)
  nach `%TEMP%/vscodelook-e2e`, ohne Caches, Logs, Lock, Projektliste, Plugin-Zustand und `confirmexit`.
  Dann startet er NetBeans mit `--jdkhome <install>/jdk` und `-J-Dvscodelook.e2e=<result.txt>`.
- [x] Ist die Property gesetzt, spielt das Modul nach „UI ready“ ein Szenario durch:
  1. Leiste im Hauptfenster vorhanden, alle Elemente sichtbar (48×48).
  2. Theme-Dateien installiert, `UIManager` liefert `ActivityBar.background = #181818`.
  3. Projects-Klick: öffnet und fokussiert. Zweiter Klick: Seitenleiste zu. Dritter Klick: wieder da.
  4. Projekt-öffnen-Dialog mit gemerkter Wahl „This Window“: die alten Projekte sind zu, das neue ist offen.
  5. Modul per `uninstalled()`-Pfad deaktivieren: Leiste weg, Konfigurationsdateien gleich dem Original.
  Es schreibt jeden Schritt als `PASS`/`FAIL <grund>` nach `result.txt` und beendet NetBeans.
- [x] Der Task wartet auf `result.txt` (Timeout 10 min pro Start) und schlägt bei einem `FAIL` fehl.
- [~] Manuell in der Test-Instanz (`%TEMP%\nb-vscode-test`): Optik mit Screenshots, Vergleich zu VS Code.

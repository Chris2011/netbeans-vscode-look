# VS Code Look – Plugins einbinden

Andere Plugins können sich in die **Activity Bar** und den **Explorer** der VS-Code-Look-Seitenleiste eintragen.
Der Vertrag ist ein Layer-Ordner im System-Dateisystem. Das Plugin braucht **keine Abhängigkeit** zu VS Code Look:

- Ist VS Code Look installiert, liest es die Einträge beim Start.
- Ist es nicht installiert, liest niemand die Ordner. Das Plugin verhält sich wie bisher mit seinem normalen
  NetBeans-Fenster (`TopComponent`, Mode, Menüeintrag).

## 1. Eigenes Fenster in die Seitenleiste (ohne Code)

Für Plugins mit einer `TopComponent`, z. B. „Opened Files“. In die `layer.xml` des Plugins:

```xml
<folder name="VSCodeLook">
    <folder name="ActivityBar">
        <file name="com-example-myplugin">
            <attr name="displayName" bundlevalue="com.example.myplugin.Bundle#CTL_MyWindow"/>
            <!-- 24x24, einfarbig; wird je Zustand eingefärbt. Ohne icon: Standard-Symbol -->
            <attr name="icon" stringvalue="com/example/myplugin/activity.svg"/>
            <!-- preferredID der TopComponent (Windows2/Components/<id>.settings) -->
            <attr name="topComponentId" stringvalue="MyWindowTopComponent"/>
            <attr name="position" intvalue="300"/>
        </file>
    </folder>
</folder>
```

Ein Klick aufs Icon öffnet das Fenster in der Seitenleisten-Spalte. Im Einzelmodus ersetzt es den aktuellen Bereich,
ein zweiter Klick schließt es. Ist kein Fenster mit dieser ID registriert, erscheint kein Icon.

## 2. Eigene Ansicht in der Seitenleiste

Statt eines Fensters eine Komponente, die VS Code Look in der Seitenleiste zeigt:

```xml
<folder name="VSCodeLook">
    <folder name="ActivityBar">
        <file name="com-example-todo">
            <attr name="displayName" stringvalue="TODOs"/>
            <attr name="icon" stringvalue="com/example/todo/todo.svg"/>
            <attr name="instanceCreate" methodvalue="com.example.todo.TodoView.create"/>
        </file>
    </folder>
</folder>
```

`TodoView.create()` ist eine öffentliche statische Methode und liefert ein `javax.swing.JComponent` oder einen
`org.openide.nodes.Node`. Ein Node wird als Baum gezeigt, mit Kontextmenü und den Aktionen des Nodes.
Eine `TopComponent` ist hier nicht erlaubt, dafür gibt es `topComponentId`.

## 3. Abschnitt im Explorer

Zusätzliche einklappbare Abschnitte unter Projects, Files und Favorites, wie „Outline“ oder „Open Editors“ in VS Code:

```xml
<folder name="VSCodeLook">
    <folder name="ExplorerSections">
        <file name="com-example-outline">
            <attr name="displayName" stringvalue="Outline"/>
            <attr name="instanceCreate" methodvalue="com.example.outline.OutlineSection.rootNode"/>
            <attr name="expanded" boolvalue="false"/>
            <attr name="position" intvalue="100"/>
        </file>
    </folder>
</folder>
```

## Regeln

- Die Reihenfolge kommt aus `position`. Die Nutzer können die Icons per Drag & Drop umsortieren.
- Explorer-Abschnitte haben den Explorer als Heimat. Die Nutzer können sie per Drag & Drop sortieren oder in einen
  anderen Bereich ziehen; der Key ist `explorer.ext.<Dateiname>`, deshalb den Dateinamen nicht ändern.
- `displayName` darf `bundlevalue` sein, `icon` ist ein Klassenpfad (SVG oder PNG).
- Die Factories laufen auf dem EDT, erst wenn die Ansicht zum ersten Mal gezeigt wird.
- Für bekannte Fremd-Plugins trägt VS Code Look die Einträge selbst in seinen eigenen Layer ein. Derzeit:
  Opened Files (`OpenFilesListTopComponent`).

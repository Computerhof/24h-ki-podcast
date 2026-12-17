# Die Bibliotheken (Media3, WorkManager, Compose, kotlinx.serialization) bringen ihre Regeln selbst mit.
# Lesbare Stacktraces für den Support:
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Glance sucht die Befehlsklasse des Widgets über ihren Namen und erzeugt sie ohne Argumente.
-keep class io.github.computerhof.kipodcast.widget.WidgetCommand { <init>(); }

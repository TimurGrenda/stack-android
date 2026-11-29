# Glance action callbacks are created by reflection from their class name.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }

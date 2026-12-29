# Keep Priority Mode components, receivers, services, and data models
-keep class com.photoai.prioritymode.** { *; }
-dontwarn org.json.**

# PDFBox-Android (on-device PDF statement parsing)
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
-dontwarn org.spongycastle.**

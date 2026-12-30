# R8 for the release build. Libraries bring their own keep rules; only what they leave out is here.

# A crash report from a phone still holds its line numbers, so mapping.txt can turn it back into names.
-keepattributes SourceFile,LineNumberTable

# Credential Manager finds its Play services provider by reflection (Google sign-in, #187).
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }

# LiteRT-LM (the assistant) brings no rules, and its native code finds these classes by name.
-keep class com.google.ai.edge.litertlm.** { *; }

# CrashJournal keeps an error's class name only when it has a package, and import failures show it.
-keepnames class * extends java.lang.Throwable

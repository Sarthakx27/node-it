# Credential Manager finds its Google Play services part by name.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }

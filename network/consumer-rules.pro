# Crash reports have the class name of an exception instead of its message, so it has to be readable
-keepnames class * extends java.lang.Exception

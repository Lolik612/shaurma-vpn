-keep class hev.htproxy.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
-repackageclasses ''
-allowaccessmodification
-renamesourcefileattribute ""
-keepattributes SourceFile

# Более плотная и запутанная обфускация (имена классов/полей/методов, несколько проходов, "агрессивные" имена)
-overloadaggressively
-flattenpackagehierarchy ''
-obfuscationdictionary proguard-dict.txt
-classobfuscationdictionary proguard-dict.txt
-packageobfuscationdictionary proguard-dict.txt
-adaptclassstrings com.shaurma.vpn.**
-adaptresourcefilenames **.png,**.json

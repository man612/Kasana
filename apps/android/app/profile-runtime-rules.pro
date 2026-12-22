# Runtime regression #249 (R8 8.10.24): Android 15 rejected a merged lambda
# in the Dock/glass draw-cache path. Keep only the named cache implementation
# out of R8 class/method optimization; renaming remains allowed. Keep normal
# global shrinking, minification, resource shrinking and other optimization.
-keep,allowobfuscation class id.lajur.lab.GlassRimDrawCache { *; }

# Keep model classes safe if reflection/serialization is ever added
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Coroutines
-dontwarn kotlinx.coroutines.**

# Keep Android components
-keep public class com.shibma.island.overlay.IslandOverlayService
-keep public class com.shibma.island.notifications.IslandNotificationListener
-keep public class com.shibma.island.MainActivity
-keep public class com.shibma.island.ui.StandbyLyricsActivity

# Shrink cleanly without stripping Compose metadata
-dontwarn androidx.compose.**
-dontwarn org.json.**

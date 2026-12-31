package io.github.clovercmd.clovtweak
import org.junit.Assert.*
import org.junit.Test
class TweakTest {
 @Test fun tweaksAreReversible() {
  assertTrue(Tweaks.all.size >= 6)
  Tweaks.all.forEach { t ->
   assertTrue(t.applyCmd.isNotBlank()); assertTrue(t.verifyCmd.isNotBlank())
   assertTrue(t.originalCmds.isNotEmpty()); assertTrue(t.restoreTemplate.contains("%1"))
  }
 }
 @Test fun defaultProfiles() {
  assertEquals(5, Profiles.defaults.size)
  assertTrue(Profiles.defaults.any { it.pkg == "com.mobile.legends" })
 }
}

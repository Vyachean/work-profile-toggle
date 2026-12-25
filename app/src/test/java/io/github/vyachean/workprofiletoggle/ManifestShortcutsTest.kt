package io.github.vyachean.workprofiletoggle

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class ManifestShortcutsTest {
    @Test
    fun everyActionHasAShortcutIntoTheClosedActivity() {
        val intents = elements("src/main/res/xml/shortcuts.xml", "intent")

        assertEquals(
            QuietModeAction.entries.map { it.intentAction },
            intents.map { it.getAttribute("android:action") },
        )
        intents.forEach {
            assertEquals(SelectedProfileActionActivity::class.java.name, it.getAttribute("android:targetClass"))
        }
    }

    /** The shortcuts carry no token, so other apps must not be able to start their target. */
    @Test
    fun theShortcutTargetIsNotExported() {
        val activity = elements("src/main/AndroidManifest.xml", "activity")
            .single { it.getAttribute("android:name") == ".SelectedProfileActionActivity" }

        assertEquals("false", activity.getAttribute("android:exported"))
        assertEquals(0, activity.getElementsByTagName("intent-filter").length)
    }

    private fun elements(path: String, tag: String): List<Element> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
            .getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }
}

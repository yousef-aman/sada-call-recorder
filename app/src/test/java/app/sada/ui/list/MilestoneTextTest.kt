package app.sada.ui.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

class MilestoneTextTest {
    private fun plural(path: String, name: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val plurals = document.getElementsByTagName("plurals")
        val node = (0 until plurals.length).map { plurals.item(it) as Element }.firstOrNull { it.getAttribute("name") == name }
            ?: return emptyMap()
        val items = node.getElementsByTagName("item")
        return (0 until items.length).associate { i ->
            val item = items.item(i) as Element
            item.getAttribute("quantity") to item.textContent
        }
    }

    private val arabic by lazy { plural("src/main/res/values-ar/strings.xml", "list_milestone") }
    private val english by lazy { plural("src/main/res/values/strings.xml", "list_milestone") }

    @Test
    fun arabicHasEveryPluralForm() {
        assertEquals(setOf("zero", "one", "two", "few", "many", "other"), arabic.keys)
    }

    @Test
    fun tenTakesThePluralNounInArabic() {
        // Arabic "few" covers 3 to 10, which includes the first milestone
        assertTrue(arabic.getValue("few").contains("مكالمات"))
    }

    @Test
    fun largerMilestonesTakeTheSingularNounInArabic() {
        for (quantity in listOf("many", "other")) {
            val text = arabic.getValue(quantity)
            assertTrue(quantity, text.contains("مكالمة"))
            assertFalse(quantity, text.contains("مكالمات"))
        }
    }

    @Test
    fun theCountIsATextArgumentSoDigitsStayWestern() {
        val integer = Regex("%(\\d\\$)?d")
        for ((quantity, text) in arabic) assertFalse(quantity, integer.containsMatchIn(text))
        for ((quantity, text) in english) assertFalse(quantity, integer.containsMatchIn(text))
        for (quantity in listOf("zero", "few", "many", "other")) assertTrue(quantity, arabic.getValue(quantity).contains("%1\$s"))
        for (quantity in listOf("one", "other")) assertTrue(quantity, english.getValue(quantity).contains("%1\$s"))
    }

    @Test
    fun englishHasOneAndOther() {
        assertEquals(setOf("one", "other"), english.keys)
        assertTrue(english.getValue("other").contains("calls"))
    }
}

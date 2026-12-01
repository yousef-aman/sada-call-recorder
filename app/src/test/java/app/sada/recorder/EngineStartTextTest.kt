package app.sada.recorder

import app.sada.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class EngineStartTextTest {
    private val strings: Map<String, String> by lazy { load("src/main/res/values-ar/strings.xml") }
    private val english: Map<String, String> by lazy { load("src/main/res/values/strings.xml") }

    private fun load(path: String, tag: String = "string"): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val nodes = document.getElementsByTagName(tag)
        return (0 until nodes.length).associate { i ->
            val node = nodes.item(i)
            node.attributes.getNamedItem("name").nodeValue to node.textContent
        }
    }

    @Test
    fun englishAndArabicHaveTheSamePlurals() {
        assertEquals(
            load("src/main/res/values-ar/strings.xml", "plurals").keys,
            load("src/main/res/values/strings.xml", "plurals").keys,
        )
    }

    @Test
    fun everyResultHasItsOwnText() {
        val texts = EngineStartResult.entries.map(EngineStartText::of)
        assertEquals(EngineStartResult.entries.size, texts.toSet().size)
    }

    @Test
    fun eachResultMapsToItsString() {
        val expected = mapOf(
            EngineStartResult.RUNNING to R.string.engine_result_running,
            EngineStartResult.NO_WIFI to R.string.engine_result_no_wifi,
            EngineStartResult.DEV_OPTIONS_OFF to R.string.engine_result_dev_options_off,
            EngineStartResult.USB_DEBUGGING_OFF to R.string.engine_result_usb_off,
            EngineStartResult.NOT_PAIRED to R.string.engine_result_not_paired,
            EngineStartResult.WIRELESS_DEBUGGING_OFF to R.string.engine_result_wireless_off,
            EngineStartResult.PORT_NOT_FOUND to R.string.engine_result_port_not_found,
            EngineStartResult.FAILED to R.string.engine_result_failed,
            EngineStartResult.IN_CALL to R.string.engine_result_in_call,
        )
        assertEquals(EngineStartResult.entries.toSet(), expected.keys)
        for ((result, text) in expected) {
            assertEquals(result.name, text, EngineStartText.of(result))
        }
    }

    @Test
    fun engineStepShowsOnlyWhatTheEngineStepCanFix() {
        assertEquals(R.string.setup_engine_body, EngineStartText.forEngineStep(null))
        assertEquals(R.string.setup_engine_body, EngineStartText.forEngineStep(EngineStartResult.RUNNING))
        // هاتان لهما خطوتاهما قبل خطوة المحرّك، فنصّهما القديم يربك بعد إصلاحهما
        assertEquals(R.string.setup_engine_body, EngineStartText.forEngineStep(EngineStartResult.DEV_OPTIONS_OFF))
        assertEquals(R.string.setup_engine_body, EngineStartText.forEngineStep(EngineStartResult.NOT_PAIRED))
        assertEquals(R.string.setup_engine_body, EngineStartText.forEngineStep(EngineStartResult.USB_DEBUGGING_OFF))
        for (result in listOf(
            EngineStartResult.IN_CALL,
            EngineStartResult.NO_WIFI,
            EngineStartResult.WIRELESS_DEBUGGING_OFF,
            EngineStartResult.PORT_NOT_FOUND,
            EngineStartResult.FAILED,
        )) {
            assertEquals(result.name, EngineStartText.of(result), EngineStartText.forEngineStep(result))
        }
    }

    @Test
    fun setupTextsAreTheAgreedWording() {
        assertEquals("فعّل Wireless debugging مرة واحدة، ثم اضغط «تشغيل».", strings["engine_result_wireless_off"])
        assertEquals(
            "لم يظهر Wireless debugging على هذه الشبكة. إذا سألك الجوال «السماح على هذه الشبكة؟» اختر «السماح دائمًا» ثم اضغط «تشغيل».",
            strings["engine_result_port_not_found"],
        )
        assertEquals(
            "افتح الإعدادات ← حول الهاتف ← معلومات البرنامج، واضغط «رقم الإصدار» سبع مرات، ثم فعّل «تصحيح أخطاء USB» من خيارات المطوّر.",
            strings["setup_developer_body"],
        )
    }

    @Test
    fun englishAndArabicHaveTheSameKeysAndPlaceholders() {
        assertEquals(strings.keys, english.keys)
        val placeholder = Regex("%\\d\\$[sd]")
        for (name in strings.keys) {
            val ar = placeholder.findAll(strings.getValue(name)).map { it.value }.sorted().toList()
            val en = placeholder.findAll(english.getValue(name)).map { it.value }.sorted().toList()
            assertEquals(name, ar, en)
        }
    }

    @Test
    fun englishResultTextsAreLatin() {
        for ((name, text) in english) {
            if (name.startsWith("engine_result_")) {
                assertTrue("$name has Arabic: $text", text.none { it in '؀'..'ۿ' })
            }
        }
    }

    @Test
    fun everyResultTextExistsAndIsArabic() {
        val names = listOf(
            "engine_result_running",
            "engine_result_no_wifi",
            "engine_result_dev_options_off",
            "engine_result_usb_off",
            "engine_result_in_call",
            "engine_result_not_paired",
            "engine_result_wireless_off",
            "engine_result_port_not_found",
            "engine_result_failed",
        )
        for (name in names) {
            val text = strings[name] ?: error("missing $name")
            assertTrue("$name is not Arabic: $text", text.any { it in '؀'..'ۿ' })
        }
    }
}

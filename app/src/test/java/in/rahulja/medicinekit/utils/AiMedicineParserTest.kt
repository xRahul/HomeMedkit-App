package `in`.rahulja.medicinekit.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AiMedicineParserTest {

    private val plainJson = """{"name":"Paracetamol","salts":"Acetaminophen","dose":"500mg"}"""

    @Test
    fun `plain json decodes`() {
        val result = AiMedicineParser.parseAiJson(plainJson)
        assertEquals("Paracetamol", result?.name)
        assertEquals("Acetaminophen", result?.salts)
        assertEquals("500mg", result?.dose)
    }

    @Test
    fun `fenced json decodes`() {
        assertEquals("Paracetamol", AiMedicineParser.parseAiJson("```json\n$plainJson\n```")?.name)
        assertEquals("Paracetamol", AiMedicineParser.parseAiJson("```JSON\n$plainJson\n```")?.name)
        assertEquals("Paracetamol", AiMedicineParser.parseAiJson("```\n$plainJson\n```")?.name)
    }

    @Test
    fun `prose around json decodes`() {
        assertEquals("Paracetamol", AiMedicineParser.parseAiJson("Here is the result:\n$plainJson\nHope this helps")?.name)
    }

    @Test
    fun `malformed or missing input returns null`() {
        assertNull(AiMedicineParser.parseAiJson(null))
        assertNull(AiMedicineParser.parseAiJson(""))
        assertNull(AiMedicineParser.parseAiJson("not json at all"))
        assertNull(AiMedicineParser.parseAiJson("""{"name":}"""))
    }

    @Test
    fun `missing fields default to empty`() {
        val result = AiMedicineParser.parseAiJson("""{"name":"Aspirin"}""")
        assertEquals("Aspirin", result?.name)
        assertEquals("", result?.salts)
    }
}

package dev.aladins.focustube.data.remote.captions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Timed text into lines: both formats, entities escaped twice, tags and empty lines dropped. */
class CaptionXmlTest {
    private fun sample(name: String) = checkNotNull(javaClass.getResource("/captions/$name")).readText()

    @Test
    fun plainFormat() {
        assertEquals(
            listOf(
                "Today we'll learn the G chord",
                "put your third finger on the low E string",
                "Tom & Jerry \"rock\""
            ),
            CaptionXml.parse(sample("timedtext.xml"))
        )
    }

    @Test
    fun srv3Format_joinsTheWordSpans() {
        assertEquals(listOf("आज हम गिटार", "seekhenge"), CaptionXml.parse(sample("timedtext_srv3.xml")))
    }

    @Test
    fun noLines_isEmpty_notXml_isNull() {
        assertEquals(emptyList<String>(), CaptionXml.parse(sample("timedtext_empty_transcript.xml")))
        assertNull(CaptionXml.parse("<html><body>Error</body></html>"))
        assertNull(CaptionXml.parse("{\"events\":[]}"))
    }

    @Test
    fun decode_numericAndNamedEntities_leavesUnknownOnes() {
        assertEquals(
            "it's — <ok> & “x” &bogus;",
            CaptionXml.decode("it&#39;s &#x2014; &lt;ok&gt; &amp; &#8220;x&#8221; &bogus;")
        )
    }
}

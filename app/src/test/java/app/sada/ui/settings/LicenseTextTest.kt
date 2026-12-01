package app.sada.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class LicenseTextTest {
    @Test
    fun hardWrappedParagraphsAreJoined() {
        val text = "   Licensed under the Apache License,\n   Version 2.0 (the \"License\");\n\n   you may not use this file."
        assertEquals("Licensed under the Apache License, Version 2.0 (the \"License\");\n\nyou may not use this file.", LicenseText.reflow(text))
    }

    @Test
    fun commentMarkersAndRulesAreDropped() {
        val text = "/* ====================================================================\n" +
            " * Copyright (c) 1998-2011 The OpenSSL Project.  All rights reserved.\n" +
            " *\n" +
            " * 1. Redistributions of source code must retain the above copyright\n" +
            " *    notice, this list of conditions and the following disclaimer.\n" +
            " */"
        assertEquals(
            "Copyright (c) 1998-2011 The OpenSSL Project.  All rights reserved.\n\n" +
                "1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.",
            LicenseText.reflow(text),
        )
    }

    @Test
    fun underlinedHeadingsKeepOnlyTheirText() {
        assertEquals("OpenSSL License", LicenseText.reflow("  OpenSSL License\n  ---------------\n"))
    }

    @Test
    fun windowsLineEndingsReadLikeUnixOnes() {
        assertEquals("a b\n\nc", LicenseText.reflow("a\r\nb\r\n\r\nc\r\n"))
    }
}

/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2027 gngrOrg

    This library is free software; you can redistribute it and/or
    modify it under the terms of the GNU Lesser General Public
    License as published by the Free Software Foundation; either
    version 2.1 of the License, or (at your option) any later version.

    This library is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    Lesser General Public License for more details.

    You should have received a copy of the GNU Lesser General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.lobobrowser.svg.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Color;

import org.junit.jupiter.api.Test;
import org.lobobrowser.svg.parse.SvgColorParser.Kind;
import org.lobobrowser.svg.parse.SvgColorParser.PaintValue;

class SvgColorParserTest {

  @Test
  void parsesKeywordsNamedHexAndRgbColors() {
    assertEquals(PaintValue.NONE, SvgColorParser.parsePaint("none"));
    assertEquals(PaintValue.NONE, SvgColorParser.parsePaint(" NONE "));
    assertEquals(PaintValue.CURRENT_COLOR, SvgColorParser.parsePaint("currentColor"));
    assertEquals(PaintValue.INHERIT, SvgColorParser.parsePaint("inherit"));

    assertEquals(PaintValue.ofColor(new Color(0xff0000)), SvgColorParser.parsePaint("red"));
    assertEquals(PaintValue.ofColor(new Color(0x336699)), SvgColorParser.parsePaint("#369"));
    assertEquals(PaintValue.ofColor(new Color(0x112233)), SvgColorParser.parsePaint("#112233"));
    assertEquals(new Color(0x11, 0x22, 0x33, 0x80), SvgColorParser.parsePaint("#11223380").color());
    assertEquals(new Color(10, 20, 30), SvgColorParser.parsePaint("rgb(10, 20, 30)").color());
    assertEquals(new Color(255, 0, 0, 128), SvgColorParser.parsePaint("rgba(255, 0, 0, 0.5)").color());
    assertEquals(Kind.COLOR, SvgColorParser.parsePaint("rebeccapurple").kind());
  }

  @Test
  void parsesUrlPaintReferencesFallbacksAndRejectsInvalidValues() {
    assertEquals(PaintValue.ofUrl("grad", null), SvgColorParser.parsePaint("url(#grad)"));
    assertEquals(PaintValue.ofUrl("grad", null), SvgColorParser.parsePaint("url('#grad')"));
    assertEquals(PaintValue.ofUrl("grad", null), SvgColorParser.parsePaint("url(\"#grad\")"));
    assertEquals(PaintValue.ofUrl("grad", PaintValue.NONE), SvgColorParser.parsePaint("url(#grad) none"));
    assertEquals(PaintValue.ofUrl("grad", PaintValue.ofColor(Color.RED)), SvgColorParser.parsePaint("url(#grad) red"));
    assertEquals(PaintValue.ofUrl("grad", PaintValue.CURRENT_COLOR), SvgColorParser.parsePaint("url(#grad) currentColor"));
    assertEquals(PaintValue.ofUrl("grad", null), SvgColorParser.parsePaint("url(#grad) notacolor"));
    assertEquals(PaintValue.NONE, SvgColorParser.parsePaint("url(no-fragment)"));
    assertEquals(PaintValue.ofColor(Color.BLUE), SvgColorParser.parsePaint("url(no-fragment) blue"));

    assertNull(SvgColorParser.parsePaint(null));
    assertNull(SvgColorParser.parsePaint("   "));
    assertNull(SvgColorParser.parsePaint("url(#unclosed"));
    assertNull(SvgColorParser.parsePaint("not-a-color"));
    assertNull(SvgColorParser.parseColor("none"));
    assertNull(SvgColorParser.parseColor("currentColor"));
  }
}
